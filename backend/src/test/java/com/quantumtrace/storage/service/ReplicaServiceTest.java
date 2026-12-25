package com.quantumtrace.storage.service;

import com.quantumtrace.evidence.service.HashingService;
import com.quantumtrace.storage.domain.EvidenceReplica;
import com.quantumtrace.storage.domain.ReplicaStatus;
import com.quantumtrace.storage.repository.EvidenceReplicaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReplicaServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T16:00:00Z");

    private EvidenceReplicaRepository replicaRepository;
    private ObjectStorageService storageService;
    private HashingService hashingService;
    private ReplicaService replicaService;

    @BeforeEach
    void setUp() {
        replicaRepository = mock(EvidenceReplicaRepository.class);
        storageService = mock(ObjectStorageService.class);
        hashingService = new HashingService();
        replicaService = new ReplicaService(
                replicaRepository, storageService, hashingService, Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void verifyReplicaMarksMissingWhenObjectAbsent() {
        EvidenceReplica replica = replica("primary", "bucket", "key", "a".repeat(64), ReplicaStatus.AVAILABLE);
        when(replicaRepository.findByEvidenceIdAndStorageNode("ev-1", "primary")).thenReturn(Optional.of(replica));
        when(storageService.exists("bucket", "key")).thenReturn(false);
        when(replicaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EvidenceReplica updated = replicaService.verifyReplica("ev-1", "primary");

        assertThat(updated.getStatus()).isEqualTo(ReplicaStatus.MISSING);
        assertThat(updated.getLastVerifiedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void verifyReplicaDetectsCorruptedBytes() {
        byte[] content = "{\"tampered\":true}".getBytes(StandardCharsets.UTF_8);
        EvidenceReplica replica = replica("primary", "bucket", "key", "a".repeat(64), ReplicaStatus.AVAILABLE);
        when(replicaRepository.findByEvidenceIdAndStorageNode("ev-1", "primary")).thenReturn(Optional.of(replica));
        when(storageService.exists("bucket", "key")).thenReturn(true);
        when(storageService.download("bucket", "key")).thenReturn(content);
        when(replicaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EvidenceReplica updated = replicaService.verifyReplica("ev-1", "primary");

        assertThat(updated.getStatus()).isEqualTo(ReplicaStatus.CORRUPTED);
    }

    @Test
    void recoverReplicaRestoresCorruptedPrimaryFromVerifiedSecondary() {
        byte[] goodBytes = "{\"valid\":true}".getBytes(StandardCharsets.UTF_8);
        String goodHash = hashingService.sha256Hex(goodBytes);

        EvidenceReplica primary = replica("primary", "primary-bucket", "key-p", goodHash, ReplicaStatus.CORRUPTED);
        EvidenceReplica secondary = replica("secondary", "secondary-bucket", "key-s", goodHash, ReplicaStatus.AVAILABLE);

        when(replicaRepository.findByEvidenceIdAndStorageNode("ev-1", "primary")).thenReturn(Optional.of(primary));
        when(replicaRepository.findByEvidenceIdOrderByStorageNodeAsc("ev-1")).thenReturn(List.of(primary, secondary));
        when(storageService.exists("secondary-bucket", "key-s")).thenReturn(true);
        when(storageService.download("secondary-bucket", "key-s")).thenReturn(goodBytes);
        when(replicaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        boolean recovered = replicaService.recoverReplica("ev-1", "primary");

        assertThat(recovered).isTrue();
        assertThat(primary.getStatus()).isEqualTo(ReplicaStatus.AVAILABLE);
        verify(storageService).upload(eq("primary-bucket"), eq("key-p"), eq(goodBytes), anyString());
    }

    @Test
    void recoverReplicaReturnsFalseWhenNoHealthyReplicaExists() {
        EvidenceReplica primary = replica("primary", "primary-bucket", "key-p", "a".repeat(64), ReplicaStatus.MISSING);
        when(replicaRepository.findByEvidenceIdAndStorageNode("ev-1", "primary")).thenReturn(Optional.of(primary));
        when(replicaRepository.findByEvidenceIdOrderByStorageNodeAsc("ev-1")).thenReturn(List.of(primary));

        assertThat(replicaService.recoverReplica("ev-1", "primary")).isFalse();
    }

    private EvidenceReplica replica(String node, String bucket, String key, String sha256, ReplicaStatus status) {
        return new EvidenceReplica("r-" + node, "ev-1", node, bucket, key, sha256, 100L, status, FIXED_NOW, FIXED_NOW);
    }
}
