package com.quantumtrace.merkle.service;

import com.quantumtrace.common.exception.ConflictException;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.evidence.domain.EvidenceRecord;
import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.repository.EvidenceRecordRepository;
import com.quantumtrace.merkle.api.dto.MerkleCommitRequest;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.api.dto.MerkleProofResponse;
import com.quantumtrace.merkle.domain.MerkleCommitment;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.domain.MerkleLeaf;
import com.quantumtrace.merkle.repository.MerkleCommitmentRepository;
import com.quantumtrace.merkle.repository.MerkleLeafRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MerkleServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T14:00:00Z");

    private EvidenceRecordRepository evidenceRepository;
    private MerkleCommitmentRepository commitmentRepository;
    private MerkleLeafRepository leafRepository;
    private MerkleTreeBuilder treeBuilder;
    private MerkleProofVerifier verifier;
    private MerkleServiceImpl merkleService;

    @BeforeEach
    void setUp() {
        evidenceRepository = mock(EvidenceRecordRepository.class);
        commitmentRepository = mock(MerkleCommitmentRepository.class);
        leafRepository = mock(MerkleLeafRepository.class);
        treeBuilder = new MerkleTreeBuilder();
        verifier = new MerkleProofVerifier(treeBuilder);
        merkleService = new MerkleServiceImpl(
                evidenceRepository, commitmentRepository, leafRepository, treeBuilder,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void commitPendingEvidenceBuildsAndPersistsCommitment() {
        EvidenceRecord r1 = evidenceRecord("ev-1", "1".repeat(64));
        EvidenceRecord r2 = evidenceRecord("ev-2", "2".repeat(64));
        EvidenceRecord r3 = evidenceRecord("ev-3", "3".repeat(64));

        when(evidenceRepository.findEligibleForMerkleCommit(eq(StorageStatus.STORED), eq(null), any()))
                .thenReturn(List.of(r1, r2, r3));
        when(commitmentRepository.findByMerkleRoot(anyString())).thenReturn(Optional.empty());
        when(commitmentRepository.save(any(MerkleCommitment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leafRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        MerkleCommitmentResponse response = merkleService.commitPendingEvidence(null);

        assertThat(response.leafCount()).isEqualTo(3);
        assertThat(response.status()).isEqualTo(MerkleCommitmentStatus.COMMITTED);
        assertThat(response.treeScheme()).isEqualTo(MerkleTreeBuilder.TREE_SCHEME);
        assertThat(response.merkleRoot()).hasSize(64);
        assertThat(response.evidenceIds()).containsExactly("ev-1", "ev-2", "ev-3");
    }

    @Test
    void commitThrowsConflictWhenNoEligibleEvidenceExists() {
        when(evidenceRepository.findEligibleForMerkleCommit(eq(StorageStatus.STORED), eq(null), any()))
                .thenReturn(List.of());

        assertThatThrownBy(() -> merkleService.commitPendingEvidence(MerkleCommitRequest.empty()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getProofReturnsIndependentlyVerifiableProof() {
        String h1 = "a".repeat(64);
        String h2 = "b".repeat(64);
        String l1 = treeBuilder.computeLeafHash(h1);
        String l2 = treeBuilder.computeLeafHash(h2);
        String root = treeBuilder.computeRootFromLeafHashes(List.of(l1, l2));

        MerkleCommitment commitment = new MerkleCommitment(
                "c-1", root, "SHA-256", MerkleTreeBuilder.TREE_SCHEME, 2, MerkleCommitmentStatus.COMMITTED, FIXED_NOW
        );
        MerkleLeaf leaf1 = new MerkleLeaf("ml-1", "c-1", "ev-1", 0, h1, l1);
        MerkleLeaf leaf2 = new MerkleLeaf("ml-2", "c-1", "ev-2", 1, h2, l2);

        when(commitmentRepository.findByMerkleRoot(root)).thenReturn(Optional.of(commitment));
        when(leafRepository.findByCommitmentIdOrderByLeafIndexAsc("c-1")).thenReturn(List.of(leaf1, leaf2));

        MerkleProofResponse proof = merkleService.getProof(root, "ev-2");

        assertThat(proof.leafIndex()).isEqualTo(1);
        assertThat(proof.treeSize()).isEqualTo(2);
        assertThat(verifier.verifyProof(proof.evidenceSha256(), proof.merkleRoot(), proof.proofSteps())).isTrue();
    }

    @Test
    void getProofThrowsNotFoundWhenRootOrEvidenceMissing() {
        when(commitmentRepository.findByMerkleRoot("x".repeat(64))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> merkleService.getProof("x".repeat(64), "ev-1"))
                .isInstanceOf(ResourceNotFoundException.class);

        MerkleCommitment commitment = new MerkleCommitment(
                "c-1", "r".repeat(64), "SHA-256", MerkleTreeBuilder.TREE_SCHEME, 1, MerkleCommitmentStatus.COMMITTED, FIXED_NOW
        );
        when(commitmentRepository.findByMerkleRoot("r".repeat(64))).thenReturn(Optional.of(commitment));
        when(leafRepository.findByCommitmentIdOrderByLeafIndexAsc("c-1")).thenReturn(List.of());
        assertThatThrownBy(() -> merkleService.getProof("r".repeat(64), "missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markAnchoredTransitionsCommitmentStatus() {
        String root = "r".repeat(64);
        MerkleCommitment commitment = new MerkleCommitment(
                "c-1", root, "SHA-256", MerkleTreeBuilder.TREE_SCHEME, 1, MerkleCommitmentStatus.COMMITTED, FIXED_NOW
        );
        when(commitmentRepository.findByMerkleRoot(root)).thenReturn(Optional.of(commitment));
        when(commitmentRepository.save(any(MerkleCommitment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leafRepository.findByCommitmentIdOrderByLeafIndexAsc("c-1")).thenReturn(List.of());

        MerkleCommitmentResponse updated = merkleService.markAnchored(root, "fabric-tx-001");

        assertThat(updated.status()).isEqualTo(MerkleCommitmentStatus.ANCHORED);
        assertThat(updated.blockchainTxId()).isEqualTo("fabric-tx-001");
        assertThat(updated.anchoredAt()).isEqualTo(FIXED_NOW);
    }

    private EvidenceRecord evidenceRecord(String id, String sha256) {
        return new EvidenceRecord(
                id, "batch-1", "evt-" + id, "org-mfg", "BATCH_TRANSFER",
                "evt-" + id + ":BATCH_TRANSFER", FIXED_NOW, FIXED_NOW, FIXED_NOW,
                "1.0", "RFC8785-JCS", "SHA-256", sha256, 200L,
                "quantumtrace-evidence", "evidence/org-mfg/batch-1/" + id + "/envelope.json",
                "etag", StorageStatus.STORED
        );
    }
}
