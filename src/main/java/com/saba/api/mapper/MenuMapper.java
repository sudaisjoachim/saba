package com.saba.api.mapper;

import com.saba.api.domain.entity.MenuCategory;
import com.saba.api.domain.entity.MenuItem;
import com.saba.api.domain.entity.ModifierGroup;
import com.saba.api.dto.response.MenuCategoryResponse;
import com.saba.api.dto.response.MenuItemResponse;
import com.saba.api.dto.response.ModifierGroupResponse;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
public class MenuMapper {

    public List<MenuCategoryResponse> toCategoryResponses(List<MenuCategory> categories) {
        return categories.stream()
                .map(this::toCategoryResponse)
                .toList();
    }

    private MenuCategoryResponse toCategoryResponse(MenuCategory category) {
        List<MenuItemResponse> items = category.getItems().stream()
                .filter(MenuItem::isAvailable)
                .sorted(Comparator.comparingInt(MenuItem::getSortOrder).thenComparing(MenuItem::getId))
                .map(this::toMenuItemResponse)
                .toList();

        return new MenuCategoryResponse(
                category.getId(),
                category.getName(),
                category.getSortOrder(),
                items
        );
    }

    private MenuItemResponse toMenuItemResponse(MenuItem item) {
        List<ModifierGroupResponse> modifierGroups = item.getModifierGroups().stream()
                .sorted(Comparator.comparingInt(ModifierGroup::getSortOrder).thenComparing(ModifierGroup::getId))
                .map(group -> new ModifierGroupResponse(
                        group.getId(),
                        group.getName(),
                        group.getMinSelect(),
                        group.getMaxSelect(),
                        group.getOptionsJson()
                ))
                .toList();

        return new MenuItemResponse(
                item.getId(),
                item.getSku(),
                item.getName(),
                item.getDescription(),
                item.getImageUrl(),
                item.getPrice(),
                item.getTaxCode(),
                item.getTaxRate(),
                modifierGroups
        );
    }
}
