package com.saba.api.repository;

import com.saba.api.domain.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findBySubmissionIdOrderByIdAsc(java.util.UUID submissionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OrderItem> findByIdAndSessionIdAndSubmissionId(Long id, java.util.UUID sessionId, java.util.UUID submissionId);

    List<OrderItem> findBySessionIdOrderByRoundNumberAscIdAsc(UUID sessionId);
}