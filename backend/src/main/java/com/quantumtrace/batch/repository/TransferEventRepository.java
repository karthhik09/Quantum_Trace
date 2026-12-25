package com.quantumtrace.batch.repository;

import com.quantumtrace.batch.entity.TransferEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TransferEventRepository extends JpaRepository<TransferEvent, Long> {
    Optional<TransferEvent> findByEventId(String eventId);
    Optional<TransferEvent> findByIdempotencyKey(String idempotencyKey);
    Page<TransferEvent> findByBatchIdOrderByEventTimestampAsc(String batchId, Pageable pageable);
}

