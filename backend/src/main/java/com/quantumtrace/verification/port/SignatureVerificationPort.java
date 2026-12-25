package com.quantumtrace.verification.port;

import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.verification.api.dto.VerificationStageResult;

/**
 * Outbound port for Developer 1's ML-DSA-65 signature verification adapter.
 * Default implementation reports UNAVAILABLE until PQC integration is wired in.
 */
public interface SignatureVerificationPort {

    VerificationStageResult verifySignature(EvidenceEnvelope envelope);
}
