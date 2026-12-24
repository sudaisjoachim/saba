package com.saba.api.controller;

import com.saba.api.domain.enums.SessionStatus;
import com.saba.api.dto.response.CheckoutSummaryResponse;
import com.saba.api.dto.response.RestaurantSessionResponse;
import com.saba.api.service.payment.CheckoutService;
import com.saba.api.service.session.RestaurantSessionService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class RestaurantSessionController {

    private final RestaurantSessionService restaurantSessionService;
    private final CheckoutService checkoutService;

    public RestaurantSessionController(RestaurantSessionService restaurantSessionService, CheckoutService checkoutService) {
        this.restaurantSessionService = restaurantSessionService;
        this.checkoutService = checkoutService;
    }

    @GetMapping("/api/v1/restaurants/{restaurantId}/sessions")
    public Page<RestaurantSessionResponse> listSessions(
            @PathVariable UUID restaurantId,
            @RequestParam(required = false) List<SessionStatus> status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return restaurantSessionService.list(restaurantId, status, pageable);
    }

    @GetMapping("/api/v1/restaurants/{restaurantId}/sessions/{sessionId}")
    public RestaurantSessionResponse getSession(@PathVariable UUID restaurantId, @PathVariable UUID sessionId) {
        return restaurantSessionService.get(restaurantId, sessionId);
    }

    @GetMapping("/api/v1/sessions/{sessionId}/checkout")
    public CheckoutSummaryResponse getCheckout(
            @PathVariable UUID sessionId,
            @RequestHeader(name = "X-Table-Token", required = false) String tableToken
    ) {
        return checkoutService.getCheckout(sessionId, tableToken);
    }
}

