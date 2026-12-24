package com.saba.api.service.payment;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.IssuedReceipt;
import com.saba.api.domain.entity.OrderItem;
import com.saba.api.domain.entity.Payment;
import com.saba.api.domain.entity.RestaurantReceiptSettings;
import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.enums.PaymentMethod;
import com.saba.api.domain.enums.PaymentStatus;
import com.saba.api.domain.enums.SessionStatus;
import com.saba.api.dto.request.CreatePaymentRequest;
import com.saba.api.dto.response.IssuedReceiptResponse;
import com.saba.api.dto.response.PaymentResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.InvalidPaymentRequestException;
import com.saba.api.exception.DuplicateRequestException;
import com.saba.api.exception.InvalidStateTransitionException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.IssuedReceiptRepository;
import com.saba.api.repository.OrderItemRepository;
import com.saba.api.repository.OrderSubmissionRepository;
import com.saba.api.repository.PaymentRepository;
import com.saba.api.repository.RestaurantReceiptSettingsRepository;
import com.saba.api.repository.TableSessionRepository;
import com.saba.api.security.GuestTableAccessService;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class PaymentService {

    private final TableSessionRepository tableSessionRepository;
    private final OrderSubmissionRepository orderSubmissionRepository;
    private final PaymentRepository paymentRepository;
    private final IssuedReceiptRepository receiptRepository;
    private final RestaurantReceiptSettingsRepository receiptSettingsRepository;
    private final AuditContextSetter auditContextSetter;
    private final ObjectMapper objectMapper;
    private final OrderItemRepository orderItemRepository;
    private final GuestTableAccessService guestTableAccessService;
    private final RestaurantRoleAuthorizer roleAuthorizer;

    public PaymentService(
            TableSessionRepository tableSessionRepository,
            OrderSubmissionRepository orderSubmissionRepository,
            PaymentRepository paymentRepository,
            IssuedReceiptRepository receiptRepository,
            RestaurantReceiptSettingsRepository receiptSettingsRepository,
            AuditContextSetter auditContextSetter,
            ObjectMapper objectMapper,
            OrderItemRepository orderItemRepository,
            GuestTableAccessService guestTableAccessService,
            RestaurantRoleAuthorizer roleAuthorizer
    ) {
        this.tableSessionRepository = tableSessionRepository;
        this.orderSubmissionRepository = orderSubmissionRepository;
        this.paymentRepository = paymentRepository;
        this.receiptRepository = receiptRepository;
        this.receiptSettingsRepository = receiptSettingsRepository;
        this.auditContextSetter = auditContextSetter;
        this.objectMapper = objectMapper;
        this.orderItemRepository = orderItemRepository;
        this.guestTableAccessService = guestTableAccessService;
        this.roleAuthorizer = roleAuthorizer;
    }

    @Transactional
    public PaymentResponse createPayment(
            UUID sessionId,
            String idempotencyKey,
            CreatePaymentRequest request,
            String requestId
    ) {
        String key = validateIdempotencyKey(idempotencyKey);
        TableSession session = tableSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.SESSION_NOT_FOUND.name(),
                        "Session was not found."
                ));
        String actorId = roleAuthorizer.require(session.getRestaurantId(), StaffRole.EMPLOYEE);
        var globallyExisting = paymentRepository.findByIdempotencyKey(key);
        if (globallyExisting.isPresent()) {
            Payment existing = globallyExisting.get();
            if (!existing.getSessionId().equals(sessionId)) {
                throw new DuplicateRequestException("This idempotency key is already used by another payment session.");
            }
            return toPaymentResponse(existing);
        }

        if (session.getStatus() == SessionStatus.PAID || session.getStatus() == SessionStatus.CLOSED) {
            throw new InvalidStateTransitionException("This session is already paid or closed.");
        }
        if (session.getStatus() != SessionStatus.OPEN
                && session.getStatus() != SessionStatus.BILLED
                && session.getStatus() != SessionStatus.REQUESTED) {
            throw new InvalidStateTransitionException("This session cannot accept payment.");
        }

        if (request.method() == PaymentMethod.MOBILE_MONEY
                && (request.providerCode() == null || request.providerCode().isBlank())) {
            throw new InvalidPaymentRequestException("providerCode is required for MOBILE_MONEY payments.");
        }
        if (request.method() != PaymentMethod.MOBILE_MONEY
                && request.providerCode() != null && !request.providerCode().isBlank()) {
            throw new InvalidPaymentRequestException("providerCode is only supported for MOBILE_MONEY payments.");
        }

        BigDecimal orderTotal = orderSubmissionRepository.sumTotal(sessionId).setScale(2, RoundingMode.HALF_UP);
        BigDecimal paidAmount = paymentRepository.sumCompletedAmount(sessionId, PaymentStatus.COMPLETED)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal remainingBefore = orderTotal.subtract(paidAmount).setScale(2, RoundingMode.HALF_UP);
        if (orderTotal.signum() <= 0) {
            throw new InvalidPaymentRequestException("There are no unpaid order totals for this session.");
        }
        if (remainingBefore.signum() <= 0) {
            throw new InvalidPaymentRequestException("This session is already paid.");
        }

        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(remainingBefore) > 0) {
            throw new InvalidPaymentRequestException("Payment amount exceeds the remaining balance.");
        }

        auditContextSetter.setActor("STAFF", actorId, requestId);
        Instant paidAt = Instant.now();
        Payment payment = paymentRepository.saveAndFlush(new Payment(
                sessionId,
                session.getRestaurantId(),
                amount,
                request.method(),
                key,
                normalize(request.externalRef()),
                normalize(request.providerCode()),
                paidAt
        ));

        BigDecimal remainingAfter = remainingBefore.subtract(amount).setScale(2, RoundingMode.HALF_UP);
        if (remainingAfter.signum() == 0) {
            session.markPaid();
            tableSessionRepository.saveAndFlush(session);
            issuedReceiptRepository(session, payment);
        } else {
            session.markBilled();
            tableSessionRepository.saveAndFlush(session);
        }
        return toPaymentResponse(payment, remainingAfter);
    }

    @Transactional(readOnly = true)
    public IssuedReceiptResponse getReceiptById(UUID receiptId, String tableToken) {
        var authorizedTable = tableToken == null || tableToken.isBlank()
                ? null
                : guestTableAccessService.requireValidTableToken(tableToken);
        UUID sessionId = receiptRepository.findSessionIdById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RECEIPT_NOT_FOUND.name(),
                        "Receipt was not found."
                ));
        if (authorizedTable != null) {
            TableSession session = tableSessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            ApiErrorCode.RECEIPT_NOT_FOUND.name(), "Receipt was not found."
                    ));
            if (!session.getTableId().equals(authorizedTable.getId())
                    || !session.getRestaurantId().equals(authorizedTable.getRestaurantId())) {
                throw new ResourceNotFoundException(ApiErrorCode.RECEIPT_NOT_FOUND.name(), "Receipt was not found.");
            }
        } else {
            authorizeReceiptRead(sessionId, null);
        }
        IssuedReceipt receipt = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RECEIPT_NOT_FOUND.name(), "Receipt was not found."
                ));
        return toReceiptResponse(receipt);
    }

    @Transactional(readOnly = true)
    public IssuedReceiptResponse getReceiptBySession(UUID sessionId, String tableToken) {
        authorizeReceiptRead(sessionId, tableToken);
        IssuedReceipt receipt = receiptRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RECEIPT_NOT_FOUND.name(),
                        "Receipt was not found for this session."
                ));
        return toReceiptResponse(receipt);
    }

    private void authorizeReceiptRead(UUID sessionId, String tableToken) {
        var authorizedTable = tableToken == null || tableToken.isBlank()
                ? null
                : guestTableAccessService.requireValidTableToken(tableToken);
        TableSession session = tableSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.SESSION_NOT_FOUND.name(), "Session was not found."
                ));
        if (tableToken == null || tableToken.isBlank()) {
            roleAuthorizer.require(session.getRestaurantId(), StaffRole.EMPLOYEE);
        } else if (!session.getTableId().equals(authorizedTable.getId())
                || !session.getRestaurantId().equals(authorizedTable.getRestaurantId())) {
            throw new ResourceNotFoundException(
                    ApiErrorCode.RECEIPT_NOT_FOUND.name(), "Receipt was not found for this session."
            );
        }
    }

    private void issuedReceiptRepository(TableSession session, Payment finalPayment) {
        if (receiptRepository.findBySessionId(session.getId()).isPresent()) {
            return;
        }
        String receiptNumber = "RCPT-" + session.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT)
                + "-" + Instant.now().getEpochSecond();

        ObjectNode snapshot = objectMapper.createObjectNode();
        snapshot.put("sessionId", session.getId().toString());
        snapshot.put("restaurantId", session.getRestaurantId().toString());
        snapshot.put("receiptNumber", receiptNumber);
        snapshot.put("paymentId", finalPayment.getId().toString());
        snapshot.put("paidAt", finalPayment.getPaidAt().toString());
        snapshot.put("orderTotal", orderSubmissionRepository.sumTotal(session.getId()).toPlainString());
        snapshot.put("paidAmount", paymentRepository.sumCompletedAmount(session.getId(), PaymentStatus.COMPLETED).toPlainString());

        // Snapshot the exact order-line state used for the issued receipt.
        ArrayNode itemsNode = snapshot.putArray("items");
        for (OrderItem item : orderItemRepository.findBySessionIdOrderByRoundNumberAscIdAsc(session.getId())) {
            ObjectNode itemNode = objectMapper.createObjectNode();
            itemNode.put("id", item.getId());
            itemNode.put("roundNumber", item.getRoundNumber());
            itemNode.put("menuItemId", item.getMenuItemId().toString());
            itemNode.put("name", item.getItemName());
            itemNode.put("quantity", item.getQuantity());
            itemNode.put("unitPrice", item.getUnitPrice().toPlainString());
            itemNode.put("taxCode", item.getTaxCode());
            itemNode.put("taxRate", item.getTaxRate().toPlainString());
            itemNode.put("subtotal", item.getLineSubtotal().toPlainString());
            itemNode.put("taxAmount", item.getLineTaxAmount().toPlainString());
            itemNode.put("total", item.getLineTotal().toPlainString());
            itemNode.set("modifiers", item.getModifiersJson());
            itemNode.put("status", item.getStatus().name());
            if (item.getNotes() != null) {
                itemNode.put("notes", item.getNotes());
            }
            itemsNode.add(itemNode);
        }

        receiptSettingsRepository.findById(session.getRestaurantId()).ifPresent(settings -> {
            snapshot.set("receiptSettings", receiptSettingsNode(settings));
        });

        receiptRepository.saveAndFlush(new IssuedReceipt(
                session.getId(),
                finalPayment.getId(),
                session.getRestaurantId(),
                receiptNumber,
                snapshot,
                finalPayment.getPaidAt()
        ));
    }

    private ObjectNode receiptSettingsNode(RestaurantReceiptSettings settings) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("legalName", settings.getLegalName());
        putIfPresent(node, "displayName", settings.getDisplayName());
        putIfPresent(node, "logoUrl", settings.getLogoUrl());
        putIfPresent(node, "taxIdentifierLabel", settings.getTaxIdentifierLabel());
        putIfPresent(node, "taxIdentifier", settings.getTaxIdentifier());
        putIfPresent(node, "addressText", settings.getAddressText());
        putIfPresent(node, "phone", settings.getPhone());
        putIfPresent(node, "email", settings.getEmail());
        putIfPresent(node, "website", settings.getWebsite());
        putIfPresent(node, "headerText", settings.getHeaderText());
        putIfPresent(node, "footerText", settings.getFooterText());
        return node;
    }

    private void putIfPresent(ObjectNode node, String field, String value) {
        if (value != null) {
            node.put(field, value);
        }
    }

    private String validateIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() > 64) {
            throw new InvalidPaymentRequestException("Idempotency-Key must contain between 1 and 64 characters.");
        }
        return key.trim();
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private PaymentResponse toPaymentResponse(Payment payment) {
        BigDecimal total = orderSubmissionRepository.sumTotal(payment.getSessionId());
        BigDecimal paid = paymentRepository.sumCompletedAmount(payment.getSessionId(), PaymentStatus.COMPLETED);
        return toPaymentResponse(payment, total.subtract(paid).setScale(2, RoundingMode.HALF_UP));
    }

    private PaymentResponse toPaymentResponse(Payment payment, BigDecimal remainingBalance) {
        return new PaymentResponse(
                payment.getId(),
                payment.getSessionId(),
                payment.getMethod().name(),
                payment.getStatus().name(),
                payment.getAmount(),
                remainingBalance,
                payment.getExternalRef(),
                payment.getProviderCode(),
                payment.getPaidAt()
        );
    }

    private IssuedReceiptResponse toReceiptResponse(IssuedReceipt receipt) {
        return new IssuedReceiptResponse(
                receipt.getId(),
                receipt.getSessionId(),
                receipt.getPaymentId(),
                receipt.getRestaurantId(),
                receipt.getReceiptNumber(),
                receipt.getSnapshot(),
                receipt.getIssuedAt()
        );
    }
}