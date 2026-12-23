package com.saba.api.repository;

import com.saba.api.domain.entity.RestaurantReceiptSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RestaurantReceiptSettingsRepository extends JpaRepository<RestaurantReceiptSettings, UUID> {
}
