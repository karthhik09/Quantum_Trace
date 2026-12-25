package com.quantumtrace.backend.evidence.service;

import com.quantumtrace.backend.evidence.dto.EvidenceMetadata;
import com.quantumtrace.backend.evidence.dto.EvidenceStoreRequest;

// Integration interface for Developer 2's MinIO / evidence-envelope module.
public interface EvidenceService {
    EvidenceMetadata storeSignedEvidence(EvidenceStoreRequest request);
    String getEvidenceEnvelope(String evidenceId);
}

