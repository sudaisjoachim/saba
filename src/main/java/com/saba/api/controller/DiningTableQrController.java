package com.saba.api.controller;

import com.saba.api.dto.response.TableQrCredentialResponse;
import com.saba.api.service.session.DiningTableQrService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/tables/{tableId}/qr-token")
public class DiningTableQrController {

    private final DiningTableQrService diningTableQrService;

    public DiningTableQrController(DiningTableQrService diningTableQrService) {
        this.diningTableQrService = diningTableQrService;
    }

    @PostMapping("/rotate")
    public TableQrCredentialResponse rotate(
            @PathVariable UUID restaurantId,
            @PathVariable UUID tableId,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return diningTableQrService.rotate(restaurantId, tableId, requestId);
    }
}

