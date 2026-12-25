package com.quantumtrace.pqc.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.quantumtrace.common.CanonicalPayloadBuilder;
import com.quantumtrace.config.IntegrationStubsConfig;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.SignatureMetadata;
import com.quantumtrace.pqc.dto.PqcVerifyRequest;
import com.quantumtrace.pqc.dto.PqcVerifyResponse;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PqcSignatureVerificationAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void usesPayloadKeyIdAndCanonicalJsonPayload() {
        PqcClient pqcClient = mock(PqcClient.class);
        when(pqcClient.verify(any(PqcVerifyRequest.class)))
                .thenReturn(new PqcVerifyResponse(true, "ORG-MFG-KEY-01", "ML-DSA-65", "VALID"));

        PqcSignatureVerificationAdapter adapter = new PqcSignatureVerificationAdapter(pqcClient, objectMapper);

        // Intentionally insert keys out of sorted order.
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("toOrg", "ORG-DIST");
        payload.put("keyId", "ORG-MFG-KEY-01");
        payload.put("batchId", "BATCH-1001");
        payload.put("quantity", 1000);

        String expectedCanonical = CanonicalPayloadBuilder.toCanonicalJson(Map.of(
                "batchId", "BATCH-1001",
                "keyId", "ORG-MFG-KEY-01",
                "quantity", 1000,
                "toOrg", "ORG-DIST"
        ));

        EvidenceEnvelope envelope = new EvidenceEnvelope(
                "1.0",
                "EVD-1",
                "BATCH-1001",
                "EVT-1",
                "ORG-MFG",
                "HANDOFF",
                Instant.parse("2026-12-25T10:00:00Z"),
                "RFC8785-JCS",
                "SHA-256",
                new SignatureMetadata("ML-DSA-65", "ORG-MFG", "pqc://keys/ORG-MFG-KEY-01", "c2ln"),
                payload
        );

        VerificationStageResult result = adapter.verifySignature(envelope);
        assertThat(result.status()).isEqualTo(VerificationStageStatus.PASSED);

        ArgumentCaptor<PqcVerifyRequest> captor = ArgumentCaptor.forClass(PqcVerifyRequest.class);
        verify(pqcClient).verify(captor.capture());
        assertThat(captor.getValue().keyId()).isEqualTo("ORG-MFG-KEY-01");
        assertThat(captor.getValue().canonicalPayload()).isEqualTo(expectedCanonical);
        assertThat(captor.getValue().domainSeparator()).isEqualTo(CanonicalPayloadBuilder.DOMAIN_HANDOFF_V1);
    }

    @Test
    void rejectsWhenKeyIdIsMissing() {
        PqcClient pqcClient = mock(PqcClient.class);
        PqcSignatureVerificationAdapter adapter = new PqcSignatureVerificationAdapter(pqcClient, objectMapper);

        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("batchId", "BATCH-1001");

        EvidenceEnvelope envelope = new EvidenceEnvelope(
                "1.0",
                "EVD-1",
                "BATCH-1001",
                "EVT-1",
                "ORG-MFG",
                "HANDOFF",
                Instant.parse("2026-12-25T10:00:00Z"),
                "RFC8785-JCS",
                "SHA-256",
                new SignatureMetadata("ML-DSA-65", "ORG-MFG", null, "c2ln"),
                payload
        );

        VerificationStageResult result = adapter.verifySignature(envelope);
        assertThat(result.status()).isEqualTo(VerificationStageStatus.FAILED);
    }

    @Test
    void realPqcClientReplacesStubWithoutBeanConflict() {
        new ApplicationContextRunner()
                .withUserConfiguration(HttpPqcClient.class, IntegrationStubsConfig.class)
                .withPropertyValues(
                        "quantumtrace.pqc.enabled=true",
                        "quantumtrace.stubs.enabled=true"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(PqcClient.class);
                    assertThat(context.getBean(PqcClient.class)).isInstanceOf(HttpPqcClient.class);
                });
    }
}

