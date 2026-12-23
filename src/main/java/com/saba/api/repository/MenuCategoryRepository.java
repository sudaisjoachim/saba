package com.saba.api.repository;

import com.saba.api.domain.entity.MenuCategory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MenuCategoryRepository extends JpaRepository<MenuCategory, UUID> {

    @EntityGraph(attributePaths = {"items", "items.modifierGroups"})
    List<MenuCategory> findDistinctByRestaurantIdAndActiveTrueOrderBySortOrderAscIdAsc(UUID restaurantId);
}
