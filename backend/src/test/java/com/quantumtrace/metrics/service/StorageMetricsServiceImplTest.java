package com.quantumtrace.metrics.service;

import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.repository.EvidenceRecordRepository;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.repository.MerkleCommitmentRepository;
import com.quantumtrace.metrics.api.dto.StorageMetricsResponse;
import com.quantumtrace.storage.domain.ReplicaStatus;
import com.quantumtrace.storage.repository.EvidenceReplicaRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StorageMetricsServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T16:30:00Z");

    @Test
    void collectsEvidenceMerkleReplicaAndEfficiencyMetrics() {
        EvidenceRecordRepository evidenceRepo = mock(EvidenceRecordRepository.class);
        MerkleCommitmentRepository commitmentRepo = mock(MerkleCommitmentRepository.class);
        EvidenceReplicaRepository replicaRepo = mock(EvidenceReplicaRepository.class);

        when(evidenceRepo.count()).thenReturn(4L);
        when(evidenceRepo.sumPayloadSizeBytes()).thenReturn(1600L);
        when(evidenceRepo.countGroupedByStorageStatus()).thenReturn(List.of(
                new Object[]{StorageStatus.STORED, 3L},
                new Object[]{StorageStatus.CORRUPTED, 1L}
        ));

        when(commitmentRepo.countByStatus(MerkleCommitmentStatus.COMMITTED)).thenReturn(2L);
        when(commitmentRepo.countByStatus(MerkleCommitmentStatus.ANCHORED)).thenReturn(1L);
        when(commitmentRepo.countByStatus(MerkleCommitmentStatus.FAILED)).thenReturn(0L);

        when(replicaRepo.count()).thenReturn(6L);
        when(replicaRepo.sumSizeBytes()).thenReturn(2400L);
        when(replicaRepo.countGroupedByStatus()).thenReturn(List.of(
                new Object[]{ReplicaStatus.AVAILABLE, 5L},
                new Object[]{ReplicaStatus.CORRUPTED, 1L}
        ));

        StorageMetricsServiceImpl service = new StorageMetricsServiceImpl(
                evidenceRepo, commitmentRepo, replicaRepo, Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        StorageMetricsResponse metrics = service.collectStorageMetrics();

        assertThat(metrics.totalEvidenceObjects()).isEqualTo(4L);
        assertThat(metrics.totalPayloadBytes()).isEqualTo(1600L);
        assertThat(metrics.averageObjectSizeBytes()).isEqualTo(400.0);
        assertThat(metrics.evidenceStorageStatusBreakdown()).containsEntry("STORED", 3L).containsEntry("CORRUPTED", 1L);
        assertThat(metrics.merkleCommitments().totalCommitments()).isEqualTo(3L);
        assertThat(metrics.merkleCommitments().anchored()).isEqualTo(1L);
        assertThat(metrics.replicas().totalReplicas()).isEqualTo(6L);
        assertThat(metrics.efficiency().replicationOverheadBytes()).isEqualTo(800L);
        assertThat(metrics.efficiency().replicationFactor()).isEqualTo(1.5);
    }

    @Test
    void handlesEmptySystemWithoutDivisionByZero() {
        EvidenceRecordRepository evidenceRepo = mock(EvidenceRecordRepository.class);
        MerkleCommitmentRepository commitmentRepo = mock(MerkleCommitmentRepository.class);
        EvidenceReplicaRepository replicaRepo = mock(EvidenceReplicaRepository.class);

        when(evidenceRepo.count()).thenReturn(0L);
        when(evidenceRepo.sumPayloadSizeBytes()).thenReturn(0L);
        when(evidenceRepo.countGroupedByStorageStatus()).thenReturn(List.of());
        when(replicaRepo.count()).thenReturn(0L);
        when(replicaRepo.sumSizeBytes()).thenReturn(0L);
        when(replicaRepo.countGroupedByStatus()).thenReturn(List.of());

        StorageMetricsServiceImpl service = new StorageMetricsServiceImpl(
                evidenceRepo, commitmentRepo, replicaRepo, Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        StorageMetricsResponse metrics = service.collectStorageMetrics();

        assertThat(metrics.averageObjectSizeBytes()).isEqualTo(0.0);
        assertThat(metrics.efficiency().replicationFactor()).isEqualTo(0.0);
        assertThat(metrics.efficiency().replicationOverheadBytes()).isEqualTo(0L);
    }
}
