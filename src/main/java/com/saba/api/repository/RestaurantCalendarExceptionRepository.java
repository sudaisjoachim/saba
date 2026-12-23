package com.saba.api.repository;

import com.saba.api.domain.entity.RestaurantCalendarException;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RestaurantCalendarExceptionRepository extends JpaRepository<RestaurantCalendarException, UUID> {

    List<RestaurantCalendarException> findByRestaurantIdAndExceptionDateBetweenOrderByExceptionDateAsc(
            UUID restaurantId,
            LocalDate startDate,
            LocalDate endDate
    );

    Optional<RestaurantCalendarException> findByRestaurantIdAndExceptionDate(
            UUID restaurantId,
            LocalDate exceptionDate
    );

    void deleteByRestaurantIdAndExceptionDate(UUID restaurantId, LocalDate exceptionDate);
}
