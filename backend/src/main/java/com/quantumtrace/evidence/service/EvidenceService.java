package com.quantumtrace.evidence.service;

import com.quantumtrace.evidence.api.dto.EvidenceDetailResponse;
import com.quantumtrace.evidence.api.dto.EvidenceUploadRequest;

/**
 * Public service contract for storing and retrieving verifiable supply-chain evidence.
 * Developer 1's modules should depend on this interface rather than internal repositories or MinIO classes.
 */
public interface EvidenceService {

    EvidenceStoreResult storeEvidence(EvidenceUploadRequest request);

    EvidenceDetailResponse getEvidence(String evidenceId);
}
