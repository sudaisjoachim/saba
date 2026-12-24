package com.saba.api.repository;

import com.saba.api.domain.entity.DiningTable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DiningTableRepository extends JpaRepository<DiningTable, UUID> {

    Optional<DiningTable> findByIdAndRestaurantId(UUID id, UUID restaurantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select diningTable from DiningTable diningTable " +
            "where diningTable.id = :tableId and diningTable.restaurantId = :restaurantId")
    Optional<DiningTable> findByIdAndRestaurantIdForUpdate(
            @Param("tableId") UUID tableId,
            @Param("restaurantId") UUID restaurantId
    );

    Optional<DiningTable> findByQrTokenHash(byte[] qrTokenHash);

    List<DiningTable> findByRestaurantIdOrderByTableNumberAsc(UUID restaurantId);
}