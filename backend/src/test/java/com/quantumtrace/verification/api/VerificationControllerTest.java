package com.quantumtrace.verification.api;

import com.quantumtrace.common.exception.GlobalExceptionHandler;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.verification.api.dto.OverallVerificationStatus;
import com.quantumtrace.verification.api.dto.VerificationReportResponse;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;
import com.quantumtrace.verification.service.EvidenceVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(VerificationController.class)
@Import(GlobalExceptionHandler.class)
class VerificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EvidenceVerificationService verificationService;

    @Test
    void verifyEvidenceReturns200WithStageBreakdown() throws Exception {
        VerificationReportResponse report = new VerificationReportResponse(
                "ev-1", OverallVerificationStatus.VERIFIED_OFFCHAIN_ONLY,
                "a".repeat(64), "a".repeat(64), "b".repeat(64), null,
                Map.of(
                        "retrieval", new VerificationStageResult(VerificationStageStatus.PASSED, "OK"),
                        "sha256Integrity", new VerificationStageResult(VerificationStageStatus.PASSED, "OK"),
                        "blockchainAnchor", new VerificationStageResult(VerificationStageStatus.UNAVAILABLE, "Pending Dev 1")
                ),
                Instant.parse("2026-12-25T15:00:00Z")
        );
        when(verificationService.verifyEvidence("ev-1")).thenReturn(report);

        mockMvc.perform(post("/api/evidence/ev-1/verify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.overallStatus").value("VERIFIED_OFFCHAIN_ONLY"))
                .andExpect(jsonPath("$.data.stages.blockchainAnchor.status").value("UNAVAILABLE"));
    }

    @Test
    void verifyEvidenceReturns404WhenMissing() throws Exception {
        when(verificationService.verifyEvidence("missing"))
                .thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(post("/api/evidence/missing/verify"))
                .andExpect(status().isNotFound());
    }
}
