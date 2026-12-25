package com.saba.api.repository;

import com.saba.api.domain.entity.MenuItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MenuItemRepository extends JpaRepository<MenuItem, UUID> {

    @EntityGraph(attributePaths = "modifierGroups")
    Optional<MenuItem> findByIdAndRestaurantIdAndAvailableTrue(UUID id, UUID restaurantId);

    List<MenuItem> findByRestaurantIdOrderBySortOrderAscIdAsc(UUID restaurantId);

    Optional<MenuItem> findByIdAndRestaurantId(UUID id, UUID restaurantId);
}