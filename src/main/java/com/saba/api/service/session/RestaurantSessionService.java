package com.saba.api.service.session;

import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.enums.PaymentStatus;
import com.saba.api.domain.enums.SessionStatus;
import com.saba.api.dto.response.RestaurantSessionResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.OrderSubmissionRepository;
import com.saba.api.repository.PaymentRepository;
import com.saba.api.repository.TableSessionRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@Service
public class RestaurantSessionService {

    private final TableSessionRepository tableSessionRepository;
    private final OrderSubmissionRepository orderSubmissionRepository;
    private final PaymentRepository paymentRepository;
    private final RestaurantRoleAuthorizer roleAuthorizer;

    public RestaurantSessionService(
            TableSessionRepository tableSessionRepository,
            OrderSubmissionRepository orderSubmissionRepository,
            PaymentRepository paymentRepository,
            RestaurantRoleAuthorizer roleAuthorizer
    ) {
        this.tableSessionRepository = tableSessionRepository;
        this.orderSubmissionRepository = orderSubmissionRepository;
        this.paymentRepository = paymentRepository;
        this.roleAuthorizer = roleAuthorizer;
    }

    @Transactional(readOnly = true)
    public Page<RestaurantSessionResponse> list(UUID restaurantId, List<SessionStatus> statuses, Pageable pageable) {
        roleAuthorizer.require(restaurantId, StaffRole.EMPLOYEE);
        Page<TableSession> sessions = statuses == null || statuses.isEmpty()
                ? tableSessionRepository.findByRestaurantIdOrderByOpenedAtDesc(restaurantId, pageable)
                : tableSessionRepository.findByRestaurantIdAndStatusInOrderByOpenedAtDesc(restaurantId, statuses, pageable);
        return sessions.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public RestaurantSessionResponse get(UUID restaurantId, UUID sessionId) {
        roleAuthorizer.require(restaurantId, StaffRole.EMPLOYEE);
        TableSession session = tableSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.SESSION_NOT_FOUND.name(), "Session was not found."));
        if (!session.getRestaurantId().equals(restaurantId)) {
            throw new ResourceNotFoundException(ApiErrorCode.SESSION_NOT_FOUND.name(), "Session was not found in this restaurant.");
        }
        return toResponse(session);
    }

    private RestaurantSessionResponse toResponse(TableSession session) {
        BigDecimal orderTotal = orderSubmissionRepository.sumTotal(session.getId()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal paidAmount = paymentRepository.sumCompletedAmount(session.getId(), PaymentStatus.COMPLETED)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal remaining = orderTotal.subtract(paidAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return new RestaurantSessionResponse(
                session.getId(), session.getTableId(), session.getStatus().name(), session.getGuestCount(),
                session.getTaxRate(), session.getOpenedAt(), orderTotal, paidAmount, remaining
        );
    }
}

