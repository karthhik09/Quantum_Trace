package com.quantumtrace.pqc.client;

import com.quantumtrace.common.CanonicalPayloadBuilder;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.SignatureMetadata;
import com.quantumtrace.pqc.dto.PqcVerifyRequest;
import com.quantumtrace.pqc.dto.PqcVerifyResponse;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;
import com.quantumtrace.verification.port.SignatureVerificationPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

// Bridges the verification module's SignatureVerificationPort to the PQC service client.
@Primary
@Component
@ConditionalOnProperty(name = "quantumtrace.pqc.enabled", havingValue = "true")
public class PqcSignatureVerificationAdapter implements SignatureVerificationPort {

    private final PqcClient pqcClient;

    public PqcSignatureVerificationAdapter(PqcClient pqcClient) {
        this.pqcClient = pqcClient;
    }

    @Override
    public VerificationStageResult verifySignature(EvidenceEnvelope envelope) {
        SignatureMetadata sig = envelope.signature();
        if (sig == null || sig.signatureBase64() == null || sig.signatureBase64().isBlank()) {
            return new VerificationStageResult(VerificationStageStatus.FAILED, "Evidence envelope is missing signature metadata");
        }

        String domain = switch (envelope.evidenceType()) {
            case "CREATED" -> CanonicalPayloadBuilder.DOMAIN_BATCH_CREATE_V1;
            case "RECEIPT" -> CanonicalPayloadBuilder.DOMAIN_RECEIPT_V1;
            default -> CanonicalPayloadBuilder.DOMAIN_HANDOFF_V1;
        };

        PqcVerifyResponse result = pqcClient.verify(new PqcVerifyRequest(
                sig.publicKeyRef(),
                sig.algorithm(),
                domain,
                envelope.payload().toString(),
                sig.signatureBase64()
        ));

        if (result.valid()) {
            return new VerificationStageResult(VerificationStageStatus.PASSED, "Signature verified: " + result.status());
        }
        return new VerificationStageResult(VerificationStageStatus.FAILED, "Signature rejected: " + result.status());
    }
}

