package com.saba.api.repository;

import com.saba.api.domain.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findBySubmissionIdOrderByIdAsc(java.util.UUID submissionId);
}
