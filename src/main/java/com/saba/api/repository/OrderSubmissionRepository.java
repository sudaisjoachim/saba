package com.saba.api.repository;

import com.saba.api.domain.entity.OrderSubmission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderSubmissionRepository extends JpaRepository<OrderSubmission, UUID> {

    Optional<OrderSubmission> findBySessionIdAndIdempotencyKey(UUID sessionId, String idempotencyKey);

    @Query("select coalesce(max(submission.roundNumber), 0) from OrderSubmission submission where submission.sessionId = :sessionId")
    int findLastRoundNumber(@Param("sessionId") UUID sessionId);

    Page<OrderSubmission> findBySessionIdOrderByRoundNumberDesc(UUID sessionId, Pageable pageable);

    List<OrderSubmission> findBySessionIdOrderByRoundNumberAsc(UUID sessionId);

    @Query("select coalesce(sum(submission.total), 0) from OrderSubmission submission where submission.sessionId = :sessionId")
    BigDecimal sumTotal(@Param("sessionId") UUID sessionId);

    @Query("select submission from OrderSubmission submission where submission.sessionId in " +
            "(select session.id from TableSession session where session.restaurantId = :restaurantId) " +
            "order by submission.roundNumber desc")
    Page<OrderSubmission> findByRestaurantId(@Param("restaurantId") UUID restaurantId, Pageable pageable);
}