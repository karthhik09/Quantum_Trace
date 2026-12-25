package com.quantumtrace.verification.port;

import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;

public class UnavailableSignatureVerificationAdapter implements SignatureVerificationPort {

    @Override
    public VerificationStageResult verifySignature(EvidenceEnvelope envelope) {
        if (envelope.signature() == null) {
            return new VerificationStageResult(
                    VerificationStageStatus.UNAVAILABLE,
                    "No signature metadata attached to evidence envelope"
            );
        }
        return new VerificationStageResult(
                VerificationStageStatus.UNAVAILABLE,
                "PQC signature verification adapter (Developer 1) is not integrated yet"
        );
    }
}
