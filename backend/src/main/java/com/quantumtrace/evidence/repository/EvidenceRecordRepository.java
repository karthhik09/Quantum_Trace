package com.quantumtrace.evidence.repository;

import com.quantumtrace.evidence.domain.EvidenceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EvidenceRecordRepository extends JpaRepository<EvidenceRecord, String> {

    Optional<EvidenceRecord> findByIdempotencyKey(String idempotencyKey);

    Optional<EvidenceRecord> findByEventIdAndEvidenceType(String eventId, String evidenceType);
}
