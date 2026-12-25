package com.quantumtrace.merkle.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record MerkleCommitRequest(
        @Size(max = 128)
        String batchId,

        @Min(value = 1, message = "maxLeaves must be at least 1")
        @Max(value = 10000, message = "maxLeaves must not exceed 10000")
        Integer maxLeaves
) {
    public static MerkleCommitRequest empty() {
        return new MerkleCommitRequest(null, null);
    }
}
