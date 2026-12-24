package com.saba.api.repository;

import com.saba.api.domain.entity.Payment;
import com.saba.api.domain.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findBySessionIdAndIdempotencyKey(UUID sessionId, String idempotencyKey);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @Query("select coalesce(sum(payment.amount), 0) from Payment payment where payment.sessionId = :sessionId and payment.status = :status")
    BigDecimal sumCompletedAmount(@Param("sessionId") UUID sessionId, @Param("status") PaymentStatus status);

    List<Payment> findBySessionIdOrderByPaidAtAscIdAsc(UUID sessionId);
}