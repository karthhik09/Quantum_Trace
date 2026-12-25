package com.quantumtrace.pqc.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.Map;

// Bridges the verification module's SignatureVerificationPort to the PQC service client.
@Primary
@Component
@ConditionalOnProperty(name = "quantumtrace.pqc.enabled", havingValue = "true")
public class PqcSignatureVerificationAdapter implements SignatureVerificationPort {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final PqcClient pqcClient;
    private final ObjectMapper objectMapper;

    public PqcSignatureVerificationAdapter(PqcClient pqcClient, ObjectMapper objectMapper) {
        this.pqcClient = pqcClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public VerificationStageResult verifySignature(EvidenceEnvelope envelope) {
        SignatureMetadata sig = envelope.signature();
        if (sig == null || sig.signatureBase64() == null || sig.signatureBase64().isBlank()) {
            return new VerificationStageResult(VerificationStageStatus.FAILED, "Evidence envelope is missing signature metadata");
        }

        String keyId = resolveKeyId(envelope.payload(), sig);
        if (keyId == null || keyId.isBlank()) {
            return new VerificationStageResult(VerificationStageStatus.FAILED, "Evidence envelope is missing keyId");
        }

        String canonicalPayload = canonicalizePayload(envelope.payload());
        if (canonicalPayload == null) {
            return new VerificationStageResult(VerificationStageStatus.FAILED, "Evidence envelope is missing payload");
        }

        String domain = switch (envelope.evidenceType()) {
            case "CREATED" -> CanonicalPayloadBuilder.DOMAIN_BATCH_CREATE_V1;
            case "RECEIPT" -> CanonicalPayloadBuilder.DOMAIN_RECEIPT_V1;
            default -> CanonicalPayloadBuilder.DOMAIN_HANDOFF_V1;
        };

        PqcVerifyResponse result = pqcClient.verify(new PqcVerifyRequest(
                keyId,
                sig.algorithm(),
                domain,
                canonicalPayload,
                sig.signatureBase64()
        ));

        if (result.valid()) {
            return new VerificationStageResult(VerificationStageStatus.PASSED, "Signature verified: " + result.status());
        }
        return new VerificationStageResult(VerificationStageStatus.FAILED, "Signature rejected: " + result.status());
    }

    private String resolveKeyId(JsonNode payload, SignatureMetadata sig) {
        if (payload != null && payload.hasNonNull("keyId")) {
            String payloadKeyId = payload.get("keyId").asText();
            if (!payloadKeyId.isBlank()) {
                return payloadKeyId;
            }
        }
        return sig.publicKeyRef();
    }

    private String canonicalizePayload(JsonNode payload) {
        if (payload == null || payload.isNull()) {
            return null;
        }
        Map<String, Object> fields = objectMapper.convertValue(payload, MAP_TYPE);
        return CanonicalPayloadBuilder.toCanonicalJson(fields);
    }
}
