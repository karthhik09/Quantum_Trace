package com.quantumtrace.evidence.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.common.exception.ConflictException;
import com.quantumtrace.common.exception.GlobalExceptionHandler;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.common.exception.StorageException;
import com.quantumtrace.evidence.api.dto.EvidenceDetailResponse;
import com.quantumtrace.evidence.api.dto.EvidenceUploadResponse;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.exception.EvidenceIntegrityException;
import com.quantumtrace.evidence.service.EvidenceService;
import com.quantumtrace.evidence.service.EvidenceStoreResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EvidenceController.class)
@Import(GlobalExceptionHandler.class)
class EvidenceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private EvidenceService evidenceService;

    private static final String VALID_REQUEST = """
            {
              "batchId": "batch-001",
              "eventId": "evt-001",
              "organisationId": "org-mfg",
              "evidenceType": "BATCH_TRANSFER",
              "eventTimestamp": "2026-12-24T16:30:00Z",
              "payload": { "temperatureC": 4.2, "carrier": "ColdLine" }
            }
            """;

    @Test
    void postEvidenceReturns201WithLocationHeaderForNewUpload() throws Exception {
        EvidenceUploadResponse uploadResponse = new EvidenceUploadResponse(
                "ev-101", "batch-001", "evt-001", "org-mfg", "BATCH_TRANSFER",
                "RFC8785-JCS", "SHA-256", "a".repeat(64), 200L,
                "quantumtrace-evidence", "evidence/org-mfg/batch-001/ev-101/envelope.json",
                StorageStatus.STORED, false, Instant.parse("2026-12-24T17:00:00Z")
        );
        when(evidenceService.storeEvidence(any())).thenReturn(new EvidenceStoreResult(uploadResponse, false));

        mockMvc.perform(post("/api/evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/evidence/ev-101"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.evidenceId").value("ev-101"))
                .andExpect(jsonPath("$.data.idempotentReplay").value(false));
    }

    @Test
    void postEvidenceReturns200ForIdempotentReplay() throws Exception {
        EvidenceUploadResponse uploadResponse = new EvidenceUploadResponse(
                "ev-101", "batch-001", "evt-001", "org-mfg", "BATCH_TRANSFER",
                "RFC8785-JCS", "SHA-256", "a".repeat(64), 200L,
                "quantumtrace-evidence", "evidence/org-mfg/batch-001/ev-101/envelope.json",
                StorageStatus.STORED, true, Instant.parse("2026-12-24T17:00:00Z")
        );
        when(evidenceService.storeEvidence(any())).thenReturn(new EvidenceStoreResult(uploadResponse, true));

        mockMvc.perform(post("/api/evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.idempotentReplay").value(true));
    }

    @Test
    void postEvidenceReturns400OnValidationFailure() throws Exception {
        mockMvc.perform(post("/api/evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"batchId\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.batchId").exists())
                .andExpect(jsonPath("$.validationErrors.eventId").exists())
                .andExpect(jsonPath("$.validationErrors.payload").exists());
    }

    @Test
    void postEvidenceReturns409OnConflict() throws Exception {
        when(evidenceService.storeEvidence(any())).thenThrow(new ConflictException("Duplicate with different content"));

        mockMvc.perform(post("/api/evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isConflict());
    }

    @Test
    void postEvidenceReturns502OnStorageError() throws Exception {
        when(evidenceService.storeEvidence(any())).thenThrow(new StorageException("MinIO unavailable"));

        mockMvc.perform(post("/api/evidence")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST))
                .andExpect(status().isBadGateway());
    }

    @Test
    void getEvidenceReturns200WithVerifiedEnvelope() throws Exception {
        EvidenceEnvelope envelope = new EvidenceEnvelope(
                "1.0", "ev-101", "batch-001", "evt-001", "org-mfg", "BATCH_TRANSFER",
                Instant.parse("2026-12-24T16:30:00Z"), "RFC8785-JCS", "SHA-256",
                null, objectMapper.readTree("{\"temperatureC\":4.2}")
        );
        EvidenceDetailResponse detail = new EvidenceDetailResponse(
                "ev-101", "batch-001", "evt-001", "org-mfg", "BATCH_TRANSFER",
                Instant.parse("2026-12-24T16:30:00Z"), Instant.parse("2026-12-24T17:00:00Z"),
                "RFC8785-JCS", "SHA-256", "a".repeat(64), 200L,
                "quantumtrace-evidence", "evidence/org-mfg/batch-001/ev-101/envelope.json",
                StorageStatus.STORED, true, envelope
        );
        when(evidenceService.getEvidence("ev-101")).thenReturn(detail);

        mockMvc.perform(get("/api/evidence/ev-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.evidenceId").value("ev-101"))
                .andExpect(jsonPath("$.data.integrityCheckPassed").value(true));
    }

    @Test
    void getEvidenceReturns404WhenMissing() throws Exception {
        when(evidenceService.getEvidence("missing")).thenThrow(new ResourceNotFoundException("Not found"));
        mockMvc.perform(get("/api/evidence/missing")).andExpect(status().isNotFound());
    }

    @Test
    void getEvidenceReturns409WhenCorrupted() throws Exception {
        when(evidenceService.getEvidence("corrupt")).thenThrow(new EvidenceIntegrityException("Hash mismatch"));
        mockMvc.perform(get("/api/evidence/corrupt")).andExpect(status().isConflict());
    }
}
