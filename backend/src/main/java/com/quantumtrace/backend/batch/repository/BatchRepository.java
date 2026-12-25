package com.quantumtrace.backend.batch.repository;

import com.quantumtrace.backend.batch.entity.BatchMetadata;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BatchRepository extends JpaRepository<BatchMetadata, Long> {
    Optional<BatchMetadata> findByBatchId(String batchId);
    boolean existsByBatchId(String batchId);
}

