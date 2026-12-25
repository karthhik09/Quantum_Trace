package com.quantumtrace.backend.evidence.service;

import com.quantumtrace.backend.evidence.dto.EvidenceMetadata;
import com.quantumtrace.backend.evidence.dto.EvidenceStoreRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Temporary in-memory adapter until Developer 2's MinIO evidence module is integrated.
@Slf4j
@Component
@ConditionalOnProperty(name = "quantumtrace.stubs.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnMissingBean(name = "realEvidenceService")
public class StubEvidenceService implements EvidenceService {

    private final Map<String, String> store = new ConcurrentHashMap<>();

    @Override
    public EvidenceMetadata storeSignedEvidence(EvidenceStoreRequest request) {
        log.warn("Using STUB in-memory EvidenceService for eventId={}", request.eventId());
        String evidenceId = "EVD-" + request.eventId();
        String envelope = request.canonicalPayload() + "|sig=" + request.signatureBase64();
        byte[] bytes = envelope.getBytes(StandardCharsets.UTF_8);
        String hash = sha256Hex(bytes);

        store.put(evidenceId, envelope);
        return new EvidenceMetadata(evidenceId, hash, "stub://memory/" + evidenceId, bytes.length);
    }

    @Override
    public String getEvidenceEnvelope(String evidenceId) {
        return store.get(evidenceId);
    }

    private String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}

