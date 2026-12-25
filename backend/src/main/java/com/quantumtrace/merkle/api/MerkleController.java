package com.quantumtrace.merkle.api;

import com.quantumtrace.common.api.ApiResponse;
import com.quantumtrace.merkle.api.dto.MerkleCommitRequest;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.api.dto.MerkleProofResponse;
import com.quantumtrace.merkle.service.MerkleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/merkle")
@Tag(name = "Merkle Tree", description = "Commit evidence hashes into Merkle roots and generate inclusion proofs")
public class MerkleController {

    private final MerkleService merkleService;

    public MerkleController(MerkleService merkleService) {
        this.merkleService = merkleService;
    }

    @PostMapping("/commit")
    @Operation(summary = "Commit Merkle root", description = "Collects eligible uncommitted evidence hashes, builds an RFC 6962 domain-separated SHA-256 Merkle tree, and persists the commitment for blockchain anchoring.")
    public ResponseEntity<ApiResponse<MerkleCommitmentResponse>> commitMerkleRoot(
            @Valid @RequestBody(required = false) MerkleCommitRequest request
    ) {
        MerkleCommitmentResponse response = merkleService.commitPendingEvidence(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created("Merkle commitment created successfully", response));
    }

    @GetMapping("/{root}/proof/{evidenceId}")
    @Operation(summary = "Generate Merkle inclusion proof", description = "Returns the ordered sibling hashes and directions proving inclusion of the specified evidence record in the given Merkle root.")
    public ResponseEntity<ApiResponse<MerkleProofResponse>> getProof(
            @PathVariable("root") String merkleRoot,
            @PathVariable("evidenceId") String evidenceId
    ) {
        MerkleProofResponse proof = merkleService.getProof(merkleRoot, evidenceId);
        return ResponseEntity.ok(ApiResponse.ok(proof));
    }
}
