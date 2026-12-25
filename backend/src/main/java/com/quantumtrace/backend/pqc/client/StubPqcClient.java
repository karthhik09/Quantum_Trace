package com.quantumtrace.backend.pqc.client;

import com.quantumtrace.backend.pqc.dto.PqcSignRequest;
import com.quantumtrace.backend.pqc.dto.PqcSignResponse;
import com.quantumtrace.backend.pqc.dto.PqcVerifyRequest;
import com.quantumtrace.backend.pqc.dto.PqcVerifyResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

// Temporary stub used until the Python FastAPI ML-DSA-65 service is integrated (Milestone 5).
// Do NOT treat stub output as real post-quantum cryptographic authentication.
@Slf4j
@Component
@ConditionalOnProperty(name = "quantumtrace.stubs.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnMissingBean(name = "realPqcClient")
public class StubPqcClient implements PqcClient {

    @Override
    public PqcSignResponse sign(PqcSignRequest request) {
        log.warn("Using STUB PQC signer for keyId={} (not real ML-DSA-65)", request.keyId());
        String stubSig = sha256Base64(request.domainSeparator() + ":" + request.canonicalPayload() + ":" + request.keyId());
        return new PqcSignResponse(request.keyId(), request.algorithm(), stubSig, 1);
    }

    @Override
    public PqcVerifyResponse verify(PqcVerifyRequest request) {
        log.warn("Using STUB PQC verifier for keyId={} (not real ML-DSA-65)", request.keyId());
        String expected = sha256Base64(request.domainSeparator() + ":" + request.canonicalPayload() + ":" + request.keyId());
        boolean matches = expected.equals(request.signatureBase64());
        return new PqcVerifyResponse(matches, request.keyId(), request.algorithm(), matches ? "STUB_VALID" : "STUB_INVALID");
    }

    private String sha256Base64(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return Base64.getEncoder().encodeToString(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}

