package com.saba.api.controller;

import com.saba.api.dto.request.UpsertMenuCategoryRequest;
import com.saba.api.dto.request.UpsertMenuItemRequest;
import com.saba.api.dto.response.MenuCategoryAdminResponse;
import com.saba.api.dto.response.MenuItemAdminResponse;
import com.saba.api.service.menu.MenuManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/menu")
public class MenuManagementController {

    private final MenuManagementService menuManagementService;

    public MenuManagementController(MenuManagementService menuManagementService) {
        this.menuManagementService = menuManagementService;
    }

    @GetMapping("/categories")
    public List<MenuCategoryAdminResponse> listCategories(@PathVariable UUID restaurantId) {
        return menuManagementService.listCategories(restaurantId);
    }

    @GetMapping("/items")
    public List<MenuItemAdminResponse> listItems(@PathVariable UUID restaurantId) {
        return menuManagementService.listItems(restaurantId);
    }

    @PostMapping("/categories")
    public ResponseEntity<MenuCategoryAdminResponse> createCategory(
            @PathVariable UUID restaurantId,
            @Valid @RequestBody UpsertMenuCategoryRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(menuManagementService.createCategory(restaurantId, request, requestId));
    }

    @PutMapping("/categories/{categoryId}")
    public MenuCategoryAdminResponse updateCategory(
            @PathVariable UUID restaurantId,
            @PathVariable UUID categoryId,
            @Valid @RequestBody UpsertMenuCategoryRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return menuManagementService.updateCategory(restaurantId, categoryId, request, requestId);
    }

    @PostMapping("/items")
    public ResponseEntity<MenuItemAdminResponse> createItem(
            @PathVariable UUID restaurantId,
            @Valid @RequestBody UpsertMenuItemRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(menuManagementService.createItem(restaurantId, request, requestId));
    }

    @PutMapping("/items/{itemId}")
    public MenuItemAdminResponse updateItem(
            @PathVariable UUID restaurantId,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpsertMenuItemRequest request,
            @RequestHeader(name = "X-Request-Id", required = false) String requestId
    ) {
        return menuManagementService.updateItem(restaurantId, itemId, request, requestId);
    }
}

