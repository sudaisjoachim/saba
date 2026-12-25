package com.saba.api.service.menu;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.MenuCategory;
import com.saba.api.domain.entity.MenuItem;
import com.saba.api.dto.request.UpsertMenuCategoryRequest;
import com.saba.api.dto.request.UpsertMenuItemRequest;
import com.saba.api.dto.response.MenuCategoryAdminResponse;
import com.saba.api.dto.response.MenuItemAdminResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.InvalidStateTransitionException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.MenuCategoryRepository;
import com.saba.api.repository.MenuItemRepository;
import com.saba.api.repository.RestaurantRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class MenuManagementService {

    private final RestaurantRepository restaurantRepository;
    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository itemRepository;
    private final RestaurantRoleAuthorizer roleAuthorizer;
    private final AuditContextSetter auditContextSetter;

    public MenuManagementService(RestaurantRepository restaurantRepository,
                                 MenuCategoryRepository categoryRepository,
                                 MenuItemRepository itemRepository,
                                 RestaurantRoleAuthorizer roleAuthorizer,
                                 AuditContextSetter auditContextSetter) {
        this.restaurantRepository = restaurantRepository;
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.roleAuthorizer = roleAuthorizer;
        this.auditContextSetter = auditContextSetter;
    }

    @Transactional(readOnly = true)
    public List<MenuCategoryAdminResponse> listCategories(UUID restaurantId) {
        roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        return categoryRepository.findByRestaurantIdOrderBySortOrderAscIdAsc(restaurantId).stream()
                .map(this::toCategory).toList();
    }

    @Transactional(readOnly = true)
    public List<MenuItemAdminResponse> listItems(UUID restaurantId) {
        roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        return itemRepository.findByRestaurantIdOrderBySortOrderAscIdAsc(restaurantId).stream()
                .map(this::toItem).toList();
    }

    @Transactional
    public MenuCategoryAdminResponse createCategory(UUID restaurantId, UpsertMenuCategoryRequest request, String requestId) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        auditContextSetter.setActor("STAFF", actorId, requestId);
        MenuCategory category = new MenuCategory(restaurantId, request.name().trim(), request.sortOrder());
        if (!request.active()) category.update(request.name().trim(), request.sortOrder(), false);
        return toCategory(categoryRepository.saveAndFlush(category));
    }

    @Transactional
    public MenuCategoryAdminResponse updateCategory(UUID restaurantId, UUID categoryId, UpsertMenuCategoryRequest request, String requestId) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        auditContextSetter.setActor("STAFF", actorId, requestId);
        MenuCategory category = categoryRepository.findByIdAndRestaurantId(categoryId, restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.MENU_ITEM_NOT_FOUND.name(), "Menu category was not found."));
        category.update(request.name().trim(), request.sortOrder(), request.active());
        return toCategory(categoryRepository.saveAndFlush(category));
    }

    @Transactional
    public MenuItemAdminResponse createItem(UUID restaurantId, UpsertMenuItemRequest request, String requestId) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        auditContextSetter.setActor("STAFF", actorId, requestId);
        MenuCategory category = categoryRepository.findByIdAndRestaurantId(request.categoryId(), restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.MENU_ITEM_NOT_FOUND.name(), "Menu category was not found."));
        validateItem(request);
        MenuItem item = new MenuItem(restaurantId, category, normalize(request.sku()), request.name().trim(),
                normalize(request.description()), normalize(request.imageUrl()), request.price(), request.taxRate(),
                normalize(request.taxCode()), request.available(), request.sortOrder());
        try {
            return toItem(itemRepository.saveAndFlush(item));
        } catch (DataIntegrityViolationException exception) {
            throw new InvalidStateTransitionException("Menu item data conflicts with an existing database constraint.");
        }
    }

    @Transactional
    public MenuItemAdminResponse updateItem(UUID restaurantId, UUID itemId, UpsertMenuItemRequest request, String requestId) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        auditContextSetter.setActor("STAFF", actorId, requestId);
        MenuItem item = itemRepository.findByIdAndRestaurantId(itemId, restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.MENU_ITEM_NOT_FOUND.name(), "Menu item was not found."));
        MenuCategory category = categoryRepository.findByIdAndRestaurantId(request.categoryId(), restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.MENU_ITEM_NOT_FOUND.name(), "Menu category was not found."));
        validateItem(request);
        item.update(category, normalize(request.sku()), request.name().trim(), normalize(request.description()),
                normalize(request.imageUrl()), request.price(), request.taxRate(), normalize(request.taxCode()),
                request.available(), request.sortOrder());
        return toItem(itemRepository.saveAndFlush(item));
    }

    private void requireRestaurant(UUID restaurantId) {
        if (restaurantRepository.findById(restaurantId).isEmpty()) {
            throw new ResourceNotFoundException(ApiErrorCode.RESTAURANT_NOT_FOUND.name(), "Restaurant was not found.");
        }
    }

    private void validateItem(UpsertMenuItemRequest request) {
        if (request.taxRate() != null && (request.taxRate().signum() < 0 || request.taxRate().compareTo(java.math.BigDecimal.ONE) > 0)) {
            throw new InvalidStateTransitionException("Tax rate must be between 0 and 1.");
        }
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private MenuCategoryAdminResponse toCategory(MenuCategory category) {
        return new MenuCategoryAdminResponse(category.getId(), category.getRestaurantId(), category.getName(),
                category.getSortOrder(), category.isActive(), category.getCreatedAt(), category.getUpdatedAt());
    }

    private MenuItemAdminResponse toItem(MenuItem item) {
        return new MenuItemAdminResponse(item.getId(), item.getRestaurantId(), item.getCategory().getId(), item.getSku(), item.getName(),
                item.getDescription(), item.getImageUrl(), item.getPrice(), item.getTaxRate(), item.getTaxCode(),
                item.isAvailable(), item.getSortOrder(), item.getCreatedAt(), item.getUpdatedAt());
    }
}

