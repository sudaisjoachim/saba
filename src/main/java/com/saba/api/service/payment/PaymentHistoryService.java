package com.saba.api.service.payment;

import com.saba.api.domain.entity.Payment;
import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.enums.PaymentStatus;
import com.saba.api.dto.response.PaymentResponse;
import com.saba.api.dto.response.SessionPaymentHistoryResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.PaymentRepository;
import com.saba.api.repository.TableSessionRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentHistoryService {

    private final TableSessionRepository tableSessionRepository;
    private final PaymentRepository paymentRepository;
    private final CheckoutService checkoutService;
    private final RestaurantRoleAuthorizer roleAuthorizer;

    public PaymentHistoryService(
            TableSessionRepository tableSessionRepository,
            PaymentRepository paymentRepository,
            CheckoutService checkoutService,
            RestaurantRoleAuthorizer roleAuthorizer
    ) {
        this.tableSessionRepository = tableSessionRepository;
        this.paymentRepository = paymentRepository;
        this.checkoutService = checkoutService;
        this.roleAuthorizer = roleAuthorizer;
    }

    @Transactional(readOnly = true)
    public SessionPaymentHistoryResponse getHistory(UUID restaurantId, UUID sessionId) {
        roleAuthorizer.require(restaurantId, StaffRole.EMPLOYEE);
        TableSession session = tableSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.SESSION_NOT_FOUND.name(), "Session was not found."));
        if (!session.getRestaurantId().equals(restaurantId)) {
            throw new ResourceNotFoundException(ApiErrorCode.SESSION_NOT_FOUND.name(), "Session was not found in this restaurant.");
        }
        var payments = paymentRepository.findBySessionIdOrderByPaidAtAscIdAsc(sessionId).stream()
                .map(this::toResponse)
                .toList();
        return new SessionPaymentHistoryResponse(checkoutService.getCheckout(sessionId, null), payments);
    }

    private PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(), payment.getSessionId(), payment.getMethod().name(), payment.getStatus().name(),
                payment.getAmount(), null, payment.getExternalRef(), payment.getProviderCode(), payment.getPaidAt()
        );
    }
}

