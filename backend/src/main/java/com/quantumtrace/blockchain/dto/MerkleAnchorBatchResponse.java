package com.quantumtrace.blockchain.dto;

import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;

import java.util.List;

// Reports both anchored commitments and failed roots from batch anchoring.
public record MerkleAnchorBatchResponse(
        List<MerkleCommitmentResponse> anchored,
        List<AnchorFailure> failed
) {
    public record AnchorFailure(String merkleRoot, String reason) {
    }
}

