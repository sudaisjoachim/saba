package com.saba.api.repository;

import com.saba.api.domain.entity.IssuedReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface IssuedReceiptRepository extends JpaRepository<IssuedReceipt, UUID> {

    Optional<IssuedReceipt> findBySessionId(UUID sessionId);

    @Query("select receipt.sessionId from IssuedReceipt receipt where receipt.id = :receiptId")
    Optional<UUID> findSessionIdById(@Param("receiptId") UUID receiptId);
}

