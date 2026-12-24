package com.saba.api.service.order;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.OrderItem;
import com.saba.api.domain.entity.OrderSubmission;
import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.enums.OrderItemStatus;
import com.saba.api.dto.response.OrderItemResponse;
import com.saba.api.dto.response.OrderSubmissionResponse;
import com.saba.api.dto.response.SelectedModifierResponse;
import com.saba.api.dto.response.TaxBreakdownResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.InvalidOrderRequestException;
import com.saba.api.exception.InvalidStateTransitionException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.OrderItemRepository;
import com.saba.api.repository.OrderSubmissionRepository;
import com.saba.api.repository.TableSessionRepository;
import com.saba.api.security.GuestTableAccessService;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderManagementService {

    private final TableSessionRepository tableSessionRepository;
    private final OrderSubmissionRepository orderSubmissionRepository;
    private final OrderItemRepository orderItemRepository;
    private final AuditContextSetter auditContextSetter;
    private final GuestTableAccessService guestTableAccessService;
    private final RestaurantRoleAuthorizer roleAuthorizer;

    public OrderManagementService(
            TableSessionRepository tableSessionRepository,
            OrderSubmissionRepository orderSubmissionRepository,
            OrderItemRepository orderItemRepository,
            AuditContextSetter auditContextSetter,
            GuestTableAccessService guestTableAccessService,
            RestaurantRoleAuthorizer roleAuthorizer
    ) {
        this.tableSessionRepository = tableSessionRepository;
        this.orderSubmissionRepository = orderSubmissionRepository;
        this.orderItemRepository = orderItemRepository;
        this.auditContextSetter = auditContextSetter;
        this.guestTableAccessService = guestTableAccessService;
        this.roleAuthorizer = roleAuthorizer;
    }

    @Transactional(readOnly = true)
    public Page<OrderSubmissionResponse> getOrders(UUID sessionId, String tableToken, Pageable pageable) {
        TableSession session;
        if (tableToken == null || tableToken.isBlank()) {
            session = requireSession(sessionId);
            roleAuthorizer.require(session.getRestaurantId(), StaffRole.EMPLOYEE);
        } else {
            session = guestTableAccessService.requireSessionAccess(sessionId, tableToken);
        }
        if (pageable.getPageSize() > 100) {
            throw new InvalidOrderRequestException("Page size must not exceed 100.");
        }
        Page<OrderSubmission> submissions = orderSubmissionRepository
                .findBySessionIdOrderByRoundNumberDesc(sessionId, pageable);
        return submissions.map(this::toSubmissionResponse);
    }

    @Transactional
    public OrderItemResponse updateStatus(
            UUID sessionId,
            UUID submissionId,
            Long itemId,
            OrderItemStatus nextStatus,
            String requestId
    ) {
        TableSession session = requireSession(sessionId);
        String actorId = roleAuthorizer.require(session.getRestaurantId(), StaffRole.EMPLOYEE);
        requireSubmission(sessionId, submissionId);
        auditContextSetter.setActor("STAFF", actorId, requestId);

        OrderItem item = orderItemRepository
                .findByIdAndSessionIdAndSubmissionId(itemId, sessionId, submissionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.ORDER_ITEM_NOT_FOUND.name(),
                        "Order item was not found."
                ));
        if (nextStatus == OrderItemStatus.CANCELLED) {
            throw new InvalidStateTransitionException(
                    "Use the cancellation endpoint to cancel an order item."
            );
        }
        item.transitionStatus(nextStatus);
        return toItemResponse(orderItemRepository.saveAndFlush(item));
    }

    @Transactional
    public OrderItemResponse cancel(
            UUID sessionId,
            UUID submissionId,
            Long itemId,
            String requestId
    ) {
        TableSession session = requireSession(sessionId);
        String actorId = roleAuthorizer.require(session.getRestaurantId(), StaffRole.EMPLOYEE);
        requireSubmission(sessionId, submissionId);
        auditContextSetter.setActor("STAFF", actorId, requestId);

        OrderItem item = orderItemRepository
                .findByIdAndSessionIdAndSubmissionId(itemId, sessionId, submissionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.ORDER_ITEM_NOT_FOUND.name(),
                        "Order item was not found."
                ));
        item.cancel();
        return toItemResponse(orderItemRepository.saveAndFlush(item));
    }

    private TableSession requireSession(UUID sessionId) {
        return tableSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    ApiErrorCode.SESSION_NOT_FOUND.name(),
                    "Session was not found."
                ));
    }

    private void requireSubmission(UUID sessionId, UUID submissionId) {
        OrderSubmission submission = orderSubmissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.ORDER_SUBMISSION_NOT_FOUND.name(),
                        "Order submission was not found."
                ));
        if (!submission.getSessionId().equals(sessionId)) {
            throw new ResourceNotFoundException(
                    ApiErrorCode.ORDER_SUBMISSION_NOT_FOUND.name(),
                    "Order submission was not found in this session."
            );
        }
    }

    public OrderSubmissionResponse toSubmissionResponse(OrderSubmission submission) {
        List<OrderItem> items = orderItemRepository
                .findBySubmissionIdOrderByIdAsc(submission.getId());
        List<OrderItemResponse> itemResponses = items.stream()
                .map(this::toItemResponse)
                .toList();

        Map<String, List<OrderItem>> itemsByTaxCode = new LinkedHashMap<>();
        for (OrderItem item : items) {
            itemsByTaxCode.computeIfAbsent(item.getTaxCode(), ignored -> new ArrayList<>()).add(item);
        }
        List<TaxBreakdownResponse> taxBreakdown = itemsByTaxCode.entrySet().stream()
                .map(entry -> {
                    var matchingItems = entry.getValue();
                    var taxableAmount = matchingItems.stream()
                            .map(OrderItem::getLineSubtotal)
                            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
                    var taxAmount = matchingItems.stream()
                            .map(OrderItem::getLineTaxAmount)
                            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
                    return new TaxBreakdownResponse(entry.getKey(), taxableAmount, taxAmount);
                })
                .toList();

        return new OrderSubmissionResponse(
                submission.getId(),
                submission.getSessionId(),
                submission.getRoundNumber(),
                submission.getSourceClient().name(),
                aggregateStatus(items).name(),
                submission.getCurrencyCode().trim(),
                submission.getSubtotal(),
                submission.getTaxAmount(),
                submission.getTotal(),
                taxBreakdown,
                itemResponses
        );
    }

    private OrderItemStatus aggregateStatus(List<OrderItem> items) {
        if (items.isEmpty()) {
            return OrderItemStatus.PENDING;
        }
        if (items.stream().allMatch(item -> item.getStatus() == OrderItemStatus.CANCELLED)) {
            return OrderItemStatus.CANCELLED;
        }
        if (items.stream().allMatch(item -> item.getStatus() == OrderItemStatus.SERVED)) {
            return OrderItemStatus.SERVED;
        }
        if (items.stream().anyMatch(item -> item.getStatus() == OrderItemStatus.KITCHEN)) {
            return OrderItemStatus.KITCHEN;
        }
        if (items.stream().allMatch(item -> item.getStatus() == OrderItemStatus.PENDING)) {
            return OrderItemStatus.PENDING;
        }
        if (items.stream().allMatch(item -> item.getStatus() == OrderItemStatus.SUBMITTED
                || item.getStatus() == OrderItemStatus.CANCELLED)) {
            return OrderItemStatus.SUBMITTED;
        }
        return OrderItemStatus.PENDING;
    }

    private OrderItemResponse toItemResponse(OrderItem item) {
        List<SelectedModifierResponse> modifiers = new ArrayList<>();
        JsonNode selections = item.getModifiersJson();
        if (selections != null && selections.isArray()) {
            for (JsonNode selection : selections) {
                modifiers.add(new SelectedModifierResponse(
                        UUID.fromString(selection.get("group_id").stringValue()),
                        selection.get("group_name").stringValue(),
                        selection.get("code").stringValue(),
                        selection.get("label").stringValue(),
                        selection.get("price_delta").decimalValue()
                ));
            }
        }
        return new OrderItemResponse(
                item.getId(),
                item.getMenuItemId(),
                item.getItemName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getTaxCode(),
                item.getTaxRate(),
                modifiers,
                item.getNotes(),
                item.getStatus().name(),
                item.getLineSubtotal(),
                item.getLineTaxAmount(),
                item.getLineTotal()
        );
    }
}