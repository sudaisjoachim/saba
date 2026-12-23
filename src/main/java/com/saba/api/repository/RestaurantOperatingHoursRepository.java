package com.saba.api.repository;

import com.saba.api.domain.entity.RestaurantOperatingHours;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RestaurantOperatingHoursRepository extends JpaRepository<RestaurantOperatingHours, UUID> {

    List<RestaurantOperatingHours> findByRestaurantIdOrderByDayOfWeekAscOpenTimeAsc(UUID restaurantId);

    void deleteByRestaurantId(UUID restaurantId);
}
