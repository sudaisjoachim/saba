package com.saba.api.repository;

import com.saba.api.domain.entity.KitchenPosOutbox;
import com.saba.api.domain.enums.KitchenPosOutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KitchenPosOutboxRepository extends JpaRepository<KitchenPosOutbox, UUID> {

    Optional<KitchenPosOutbox> findBySubmissionId(UUID submissionId);

    Optional<KitchenPosOutbox> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            select event from KitchenPosOutbox event
            where event.status in :statuses
              and event.nextAttemptAt <= :now
              and (event.claimedUntil is null or event.claimedUntil <= :now)
            order by event.nextAttemptAt asc, event.createdAt asc
            """)
    List<KitchenPosOutbox> findDue(@Param("statuses") List<KitchenPosOutboxStatus> statuses,
                                   @Param("now") Instant now);

    Optional<KitchenPosOutbox> findBySessionIdAndSubmissionId(UUID sessionId, UUID submissionId);
}

