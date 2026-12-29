package com.quantumtrace.blockchain.controller;

import com.quantumtrace.blockchain.dto.MerkleAnchorBatchResponse;
import com.quantumtrace.blockchain.service.MerkleAnchoringService;
import com.quantumtrace.common.api.ApiResponse;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/merkle")
@RequiredArgsConstructor
@Tag(name = "Merkle Anchoring", description = "Anchor committed Merkle roots on Hyperledger Fabric")
public class MerkleAnchorController {

    private final MerkleAnchoringService anchoringService;

    @PostMapping("/anchor")
    @Operation(summary = "Anchor all pending Merkle commitments on Fabric")
    public ResponseEntity<ApiResponse<MerkleAnchorBatchResponse>> anchorPending() {
        MerkleAnchorBatchResponse result = anchoringService.anchorPendingCommitments();
        return ResponseEntity.ok(ApiResponse.ok("Merkle anchoring run completed", result));
    }

    @PostMapping("/{root}/anchor")
    @Operation(summary = "Anchor a specific Merkle root on Fabric (idempotent if already anchored)")
    public ResponseEntity<ApiResponse<MerkleCommitmentResponse>> anchorRoot(@PathVariable("root") String merkleRoot) {
        MerkleCommitmentResponse anchored = anchoringService.anchorRoot(merkleRoot);
        return ResponseEntity.ok(ApiResponse.ok("Merkle root anchored", anchored));
    }
}
