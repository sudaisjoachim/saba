package com.saba.api.repository;

import com.saba.api.domain.entity.DiningTable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DiningTableRepository extends JpaRepository<DiningTable, UUID> {

    Optional<DiningTable> findByIdAndRestaurantId(UUID id, UUID restaurantId);
}
