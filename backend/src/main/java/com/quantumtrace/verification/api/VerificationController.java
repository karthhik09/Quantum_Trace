package com.quantumtrace.verification.api;

import com.quantumtrace.common.api.ApiResponse;
import com.quantumtrace.verification.api.dto.VerificationReportResponse;
import com.quantumtrace.verification.service.EvidenceVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/evidence")
@Tag(name = "Evidence Verification", description = "Independent staged verification of stored evidence records")
public class VerificationController {

    private final EvidenceVerificationService verificationService;

    public VerificationController(EvidenceVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @PostMapping("/{id}/verify")
    @Operation(summary = "Verify evidence", description = "Runs independent verification stages (retrieval, canonicalization, SHA-256, Merkle proof, root consistency, signature port, blockchain anchor port) and reports each status separately.")
    public ResponseEntity<ApiResponse<VerificationReportResponse>> verifyEvidence(@PathVariable("id") String evidenceId) {
        VerificationReportResponse report = verificationService.verifyEvidence(evidenceId);
        return ResponseEntity.ok(ApiResponse.ok("Verification completed", report));
    }
}
