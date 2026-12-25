package com.quantumtrace.evidence.api;

import com.quantumtrace.common.api.ApiResponse;
import com.quantumtrace.evidence.api.dto.EvidenceDetailResponse;
import com.quantumtrace.evidence.api.dto.EvidenceUploadRequest;
import com.quantumtrace.evidence.api.dto.EvidenceUploadResponse;
import com.quantumtrace.evidence.service.EvidenceService;
import com.quantumtrace.evidence.service.EvidenceStoreResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/evidence")
@Tag(name = "Evidence Management", description = "Upload and retrieve verifiable supply-chain evidence objects")
public class EvidenceController {

    private final EvidenceService evidenceService;

    public EvidenceController(EvidenceService evidenceService) {
        this.evidenceService = evidenceService;
    }

    @PostMapping
    @Operation(summary = "Upload evidence", description = "Canonicalizes evidence using RFC 8785 (JCS), hashes with SHA-256, stores envelope in MinIO, and persists metadata in PostgreSQL.")
    public ResponseEntity<ApiResponse<EvidenceUploadResponse>> uploadEvidence(
            @Valid @RequestBody EvidenceUploadRequest request
    ) {
        EvidenceStoreResult result = evidenceService.storeEvidence(request);
        EvidenceUploadResponse body = result.response();
        if (result.duplicate()) {
            return ResponseEntity.ok(ApiResponse.ok("Idempotent replay: existing evidence returned", body));
        }
        return ResponseEntity
                .created(URI.create("/api/evidence/" + body.evidenceId()))
                .body(ApiResponse.created("Evidence stored successfully", body));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve evidence", description = "Retrieves evidence metadata and object envelope from MinIO after verifying its SHA-256 digest.")
    public ResponseEntity<ApiResponse<EvidenceDetailResponse>> getEvidence(@PathVariable("id") String evidenceId) {
        EvidenceDetailResponse detail = evidenceService.getEvidence(evidenceId);
        return ResponseEntity.ok(ApiResponse.ok(detail));
    }
}
