package com.quantumtrace.merkle.api.dto;

import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;

import java.time.Instant;
import java.util.List;

public record MerkleCommitmentResponse(
        String commitmentId,
        String merkleRoot,
        String hashAlgorithm,
        String treeScheme,
        int leafCount,
        MerkleCommitmentStatus status,
        String blockchainTxId,
        Instant committedAt,
        Instant anchoredAt,
        List<String> evidenceIds
) {
}
