package com.quantumtrace.merkle.api.dto;

import com.quantumtrace.merkle.domain.MerkleProofStep;

import java.time.Instant;
import java.util.List;

public record MerkleProofResponse(
        String merkleRoot,
        String evidenceId,
        String evidenceSha256,
        String leafHash,
        int leafIndex,
        int treeSize,
        String hashAlgorithm,
        String treeScheme,
        List<MerkleProofStep> proofSteps,
        Instant committedAt
) {
}
