package com.saba.api.repository;

import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.enums.SessionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface TableSessionRepository extends JpaRepository<TableSession, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select session from TableSession session where session.id = :sessionId")
	Optional<TableSession> findByIdForUpdate(@Param("sessionId") UUID sessionId);

    Optional<TableSession> findFirstByTableIdAndStatusInOrderByOpenedAtDesc(UUID tableId, List<SessionStatus> statuses);

    Page<TableSession> findByRestaurantIdOrderByOpenedAtDesc(
            UUID restaurantId,
            Pageable pageable
    );

    Page<TableSession> findByRestaurantIdAndStatusInOrderByOpenedAtDesc(
            UUID restaurantId,
            List<SessionStatus> statuses,
            Pageable pageable
    );
}