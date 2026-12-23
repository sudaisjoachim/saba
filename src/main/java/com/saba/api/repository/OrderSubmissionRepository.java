package com.saba.api.repository;

import com.saba.api.domain.entity.OrderSubmission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface OrderSubmissionRepository extends JpaRepository<OrderSubmission, UUID> {

    Optional<OrderSubmission> findBySessionIdAndIdempotencyKey(UUID sessionId, String idempotencyKey);

    @Query("select coalesce(max(submission.roundNumber), 0) from OrderSubmission submission where submission.sessionId = :sessionId")
    int findLastRoundNumber(@Param("sessionId") UUID sessionId);
}
