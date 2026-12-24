package com.saba.api.service.order;

import com.saba.api.dto.response.OrderSubmissionResponse;
import com.saba.api.repository.OrderSubmissionRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class RestaurantOrderQueueService {

    private final OrderSubmissionRepository orderSubmissionRepository;
    private final OrderManagementService orderManagementService;
    private final RestaurantRoleAuthorizer roleAuthorizer;

    public RestaurantOrderQueueService(
            OrderSubmissionRepository orderSubmissionRepository,
            OrderManagementService orderManagementService,
            RestaurantRoleAuthorizer roleAuthorizer
    ) {
        this.orderSubmissionRepository = orderSubmissionRepository;
        this.orderManagementService = orderManagementService;
        this.roleAuthorizer = roleAuthorizer;
    }

    @Transactional(readOnly = true)
    public Page<OrderSubmissionResponse> queue(UUID restaurantId, Pageable pageable) {
        roleAuthorizer.require(restaurantId, StaffRole.EMPLOYEE);
        return orderSubmissionRepository.findByRestaurantId(restaurantId, pageable)
                .map(orderManagementService::toSubmissionResponse);
    }
}

