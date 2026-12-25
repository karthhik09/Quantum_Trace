package com.quantumtrace.metrics.api.dto;

import java.time.Instant;
import java.util.Map;

public record StorageMetricsResponse(
        long totalEvidenceObjects,
        long totalPayloadBytes,
        double averageObjectSizeBytes,
        Map<String, Long> evidenceStorageStatusBreakdown,
        MerkleMetrics merkleCommitments,
        ReplicaMetrics replicas,
        StorageEfficiencyMetrics efficiency,
        Instant generatedAt
) {
    public record MerkleMetrics(
            long totalCommitments,
            long committedPendingAnchor,
            long anchored,
            long failed
    ) {
    }

    public record ReplicaMetrics(
            long totalReplicas,
            long totalReplicaBytes,
            Map<String, Long> statusBreakdown
    ) {
    }

    public record StorageEfficiencyMetrics(
            long replicationOverheadBytes,
            double replicationFactor,
            String replicationScopeNote
    ) {
    }
}
