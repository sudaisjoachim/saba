package com.saba.api.repository;

import com.saba.api.domain.entity.Restaurant;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RestaurantRepository extends JpaRepository<Restaurant, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select restaurant from Restaurant restaurant where restaurant.id = :restaurantId")
	Optional<Restaurant> findByIdForUpdate(@Param("restaurantId") UUID restaurantId);
}
