package com.quantumtrace.evidence.repository;

import com.quantumtrace.evidence.domain.EvidenceRecord;
import com.quantumtrace.evidence.domain.StorageStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EvidenceRecordRepository extends JpaRepository<EvidenceRecord, String> {

    Optional<EvidenceRecord> findByIdempotencyKey(String idempotencyKey);

    Optional<EvidenceRecord> findByEventIdAndEvidenceType(String eventId, String evidenceType);

    @Query("""
            SELECT e FROM EvidenceRecord e
            WHERE e.storageStatus = :status
              AND (:batchId IS NULL OR e.batchId = :batchId)
              AND NOT EXISTS (
                  SELECT 1 FROM MerkleLeaf ml WHERE ml.evidenceId = e.evidenceId
              )
            ORDER BY e.createdAt ASC, e.evidenceId ASC
            """)
    List<EvidenceRecord> findEligibleForMerkleCommit(
            @Param("status") StorageStatus status,
            @Param("batchId") String batchId,
            Pageable pageable
    );

    long countByStorageStatus(StorageStatus status);

    @Query("SELECT COALESCE(SUM(e.payloadSizeBytes), 0) FROM EvidenceRecord e")
    long sumPayloadSizeBytes();

    @Query("SELECT e.storageStatus, COUNT(e) FROM EvidenceRecord e GROUP BY e.storageStatus")
    List<Object[]> countGroupedByStorageStatus();
}
