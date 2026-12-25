package com.quantumtrace.merkle.domain;

public record MerkleProofStep(
        String siblingHash,
        SiblingPosition position
) {
}
