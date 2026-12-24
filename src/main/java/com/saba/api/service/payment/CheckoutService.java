package com.saba.api.service.payment;

import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.enums.PaymentStatus;
import com.saba.api.domain.enums.SessionStatus;
import com.saba.api.dto.response.CheckoutSummaryResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.OrderSubmissionRepository;
import com.saba.api.repository.PaymentRepository;
import com.saba.api.repository.RestaurantRepository;
import com.saba.api.repository.TableSessionRepository;
import com.saba.api.security.GuestTableAccessService;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
public class CheckoutService {

    private final TableSessionRepository tableSessionRepository;
    private final OrderSubmissionRepository orderSubmissionRepository;
    private final PaymentRepository paymentRepository;
    private final RestaurantRepository restaurantRepository;
    private final GuestTableAccessService guestTableAccessService;
    private final RestaurantRoleAuthorizer roleAuthorizer;

    public CheckoutService(
            TableSessionRepository tableSessionRepository,
            OrderSubmissionRepository orderSubmissionRepository,
            PaymentRepository paymentRepository,
            RestaurantRepository restaurantRepository,
            GuestTableAccessService guestTableAccessService,
            RestaurantRoleAuthorizer roleAuthorizer
    ) {
        this.tableSessionRepository = tableSessionRepository;
        this.orderSubmissionRepository = orderSubmissionRepository;
        this.paymentRepository = paymentRepository;
        this.restaurantRepository = restaurantRepository;
        this.guestTableAccessService = guestTableAccessService;
        this.roleAuthorizer = roleAuthorizer;
    }

    @Transactional(readOnly = true)
    public CheckoutSummaryResponse getCheckout(UUID sessionId, String tableToken) {
        TableSession session;
        if (tableToken == null || tableToken.isBlank()) {
            session = tableSessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.SESSION_NOT_FOUND.name(), "Session was not found."));
            roleAuthorizer.require(session.getRestaurantId(), StaffRole.EMPLOYEE);
        } else {
            session = guestTableAccessService.requireSessionAccess(sessionId, tableToken);
        }

        BigDecimal orderTotal = orderSubmissionRepository.sumTotal(sessionId).setScale(2, RoundingMode.HALF_UP);
        BigDecimal paidAmount = paymentRepository.sumCompletedAmount(sessionId, PaymentStatus.COMPLETED)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal remaining = orderTotal.subtract(paidAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        boolean paymentAvailable = remaining.signum() > 0
                && (session.getStatus() == SessionStatus.OPEN
                || session.getStatus() == SessionStatus.BILLED
                || session.getStatus() == SessionStatus.REQUESTED);
        String currencyCode = restaurantRepository.findById(session.getRestaurantId())
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.RESTAURANT_NOT_FOUND.name(), "Restaurant was not found."))
                .getCurrencyCode().trim();
        return new CheckoutSummaryResponse(sessionId, currencyCode, session.getStatus().name(), orderTotal, paidAmount, remaining, paymentAvailable);
    }
}

