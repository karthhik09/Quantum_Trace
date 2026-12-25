package com.quantumtrace.metrics.service;

import com.quantumtrace.evidence.repository.EvidenceRecordRepository;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.repository.MerkleCommitmentRepository;
import com.quantumtrace.metrics.api.dto.StorageMetricsResponse;
import com.quantumtrace.storage.repository.EvidenceReplicaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StorageMetricsServiceImpl implements StorageMetricsService {

    private static final String REPLICATION_SCOPE_NOTE =
            "Tracks persisted object replicas and supports single-object recovery from healthy replicas. "
                    + "Distributed multi-node MinIO erasure coding and automated healing are planned for production.";

    private final EvidenceRecordRepository evidenceRepository;
    private final MerkleCommitmentRepository commitmentRepository;
    private final EvidenceReplicaRepository replicaRepository;
    private final Clock clock;

    @Autowired
    public StorageMetricsServiceImpl(
            EvidenceRecordRepository evidenceRepository,
            MerkleCommitmentRepository commitmentRepository,
            EvidenceReplicaRepository replicaRepository
    ) {
        this(evidenceRepository, commitmentRepository, replicaRepository, Clock.systemUTC());
    }

    StorageMetricsServiceImpl(
            EvidenceRecordRepository evidenceRepository,
            MerkleCommitmentRepository commitmentRepository,
            EvidenceReplicaRepository replicaRepository,
            Clock clock
    ) {
        this.evidenceRepository = evidenceRepository;
        this.commitmentRepository = commitmentRepository;
        this.replicaRepository = replicaRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public StorageMetricsResponse collectStorageMetrics() {
        long totalEvidence = evidenceRepository.count();
        long totalPayloadBytes = evidenceRepository.sumPayloadSizeBytes();
        double averageSize = totalEvidence == 0 ? 0.0 : (double) totalPayloadBytes / totalEvidence;
        Map<String, Long> evidenceBreakdown = toEnumCountMap(evidenceRepository.countGroupedByStorageStatus());

        long pendingAnchor = commitmentRepository.countByStatus(MerkleCommitmentStatus.COMMITTED);
        long anchored = commitmentRepository.countByStatus(MerkleCommitmentStatus.ANCHORED);
        long failedCommitments = commitmentRepository.countByStatus(MerkleCommitmentStatus.FAILED);
        long totalCommitments = pendingAnchor + anchored + failedCommitments;

        long totalReplicas = replicaRepository.count();
        long totalReplicaBytes = replicaRepository.sumSizeBytes();
        Map<String, Long> replicaBreakdown = toEnumCountMap(replicaRepository.countGroupedByStatus());

        long overheadBytes = Math.max(0L, totalReplicaBytes - totalPayloadBytes);
        double replicationFactor = totalEvidence == 0 ? 0.0 : (double) totalReplicas / totalEvidence;

        return new StorageMetricsResponse(
                totalEvidence,
                totalPayloadBytes,
                averageSize,
                evidenceBreakdown,
                new StorageMetricsResponse.MerkleMetrics(totalCommitments, pendingAnchor, anchored, failedCommitments),
                new StorageMetricsResponse.ReplicaMetrics(totalReplicas, totalReplicaBytes, replicaBreakdown),
                new StorageMetricsResponse.StorageEfficiencyMetrics(overheadBytes, replicationFactor, REPLICATION_SCOPE_NOTE),
                Instant.now(clock)
        );
    }

    private Map<String, Long> toEnumCountMap(List<Object[]> rows) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length == 2 && row[0] != null && row[1] instanceof Number count) {
                map.put(row[0].toString(), count.longValue());
            }
        }
        return map;
    }
}
