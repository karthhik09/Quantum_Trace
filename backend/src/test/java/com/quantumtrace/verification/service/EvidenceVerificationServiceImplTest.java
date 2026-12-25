package com.quantumtrace.verification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.EvidenceRecord;
import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.repository.EvidenceRecordRepository;
import com.quantumtrace.evidence.service.CanonicalJsonService;
import com.quantumtrace.evidence.service.HashingService;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.api.dto.MerkleProofResponse;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.service.MerkleProofVerifier;
import com.quantumtrace.merkle.service.MerkleService;
import com.quantumtrace.merkle.service.MerkleTreeBuilder;
import com.quantumtrace.storage.service.ObjectStorageService;
import com.quantumtrace.verification.api.dto.OverallVerificationStatus;
import com.quantumtrace.verification.api.dto.VerificationReportResponse;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;
import com.quantumtrace.verification.port.BlockchainAnchorReader;
import com.quantumtrace.verification.port.SignatureVerificationPort;
import com.quantumtrace.verification.port.UnavailableBlockchainAnchorAdapter;
import com.quantumtrace.verification.port.UnavailableSignatureVerificationAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EvidenceVerificationServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T15:00:00Z");

    private EvidenceRecordRepository evidenceRepository;
    private ObjectStorageService storageService;
    private CanonicalJsonService canonicalJsonService;
    private HashingService hashingService;
    private MerkleService merkleService;
    private MerkleTreeBuilder treeBuilder;
    private MerkleProofVerifier proofVerifier;
    private ObjectMapper mapper;

    private EvidenceEnvelope envelope;
    private byte[] canonicalBytes;
    private String sha256;
    private EvidenceRecord record;

    @BeforeEach
    void setUp() throws Exception {
        evidenceRepository = mock(EvidenceRecordRepository.class);
        storageService = mock(ObjectStorageService.class);
        canonicalJsonService = new CanonicalJsonService();
        hashingService = new HashingService();
        merkleService = mock(MerkleService.class);
        treeBuilder = new MerkleTreeBuilder();
        proofVerifier = new MerkleProofVerifier(treeBuilder);
        mapper = new ObjectMapper();

        envelope = new EvidenceEnvelope(
                "1.0", "ev-1", "batch-1", "evt-1", "org-mfg", "BATCH_TRANSFER",
                Instant.parse("2026-12-25T13:00:00Z"), CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM, null, mapper.readTree("{\"tempC\":4}")
        );
        canonicalBytes = canonicalJsonService.canonicalizeToUtf8(envelope);
        sha256 = hashingService.sha256Hex(canonicalBytes);
        record = new EvidenceRecord(
                "ev-1", "batch-1", "evt-1", "org-mfg", "BATCH_TRANSFER", "evt-1:BATCH_TRANSFER",
                Instant.parse("2026-12-25T13:00:00Z"), FIXED_NOW, FIXED_NOW, "1.0",
                CanonicalJsonService.CANONICALIZATION_SPEC, HashingService.ALGORITHM, sha256,
                canonicalBytes.length, "quantumtrace-evidence", "evidence/org-mfg/batch-1/ev-1/envelope.json",
                "etag", StorageStatus.STORED
        );
    }

    @Test
    void returnsVerifiedOffchainOnlyWhenExternalAdaptersAreUnavailable() {
        String leafHash = treeBuilder.computeLeafHash(sha256);
        String root = treeBuilder.computeRootFromLeafHashes(List.of(leafHash));

        when(evidenceRepository.findById("ev-1")).thenReturn(Optional.of(record));
        when(storageService.download(record.getObjectBucket(), record.getObjectKey())).thenReturn(canonicalBytes);
        when(merkleService.getCommitmentByEvidenceId("ev-1")).thenReturn(Optional.of(
                new MerkleCommitmentResponse("c-1", root, "SHA-256", MerkleTreeBuilder.TREE_SCHEME,
                        1, MerkleCommitmentStatus.COMMITTED, null, FIXED_NOW, null, List.of("ev-1"))
        ));
        when(merkleService.getProof(root, "ev-1")).thenReturn(
                new MerkleProofResponse(root, "ev-1", sha256, leafHash, 0, 1,
                        "SHA-256", MerkleTreeBuilder.TREE_SCHEME, List.of(), FIXED_NOW)
        );

        EvidenceVerificationServiceImpl service = new EvidenceVerificationServiceImpl(
                evidenceRepository, storageService, canonicalJsonService, hashingService,
                merkleService, proofVerifier,
                new UnavailableSignatureVerificationAdapter(),
                new UnavailableBlockchainAnchorAdapter(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        VerificationReportResponse report = service.verifyEvidence("ev-1");

        assertThat(report.overallStatus()).isEqualTo(OverallVerificationStatus.VERIFIED_OFFCHAIN_ONLY);
        assertThat(report.stages().get("retrieval").status()).isEqualTo(VerificationStageStatus.PASSED);
        assertThat(report.stages().get("canonicalization").status()).isEqualTo(VerificationStageStatus.PASSED);
        assertThat(report.stages().get("sha256Integrity").status()).isEqualTo(VerificationStageStatus.PASSED);
        assertThat(report.stages().get("merkleInclusion").status()).isEqualTo(VerificationStageStatus.PASSED);
        assertThat(report.stages().get("rootConsistency").status()).isEqualTo(VerificationStageStatus.PASSED);
        assertThat(report.stages().get("signatureCheck").status()).isEqualTo(VerificationStageStatus.UNAVAILABLE);
        assertThat(report.stages().get("blockchainAnchor").status()).isEqualTo(VerificationStageStatus.UNAVAILABLE);
    }

    @Test
    void returnsVerifiedFullWhenAllStagesIncludingDev1PortsPass() {
        String leafHash = treeBuilder.computeLeafHash(sha256);
        String root = treeBuilder.computeRootFromLeafHashes(List.of(leafHash));

        when(evidenceRepository.findById("ev-1")).thenReturn(Optional.of(record));
        when(storageService.download(record.getObjectBucket(), record.getObjectKey())).thenReturn(canonicalBytes);
        when(merkleService.getCommitmentByEvidenceId("ev-1")).thenReturn(Optional.of(
                new MerkleCommitmentResponse("c-1", root, "SHA-256", MerkleTreeBuilder.TREE_SCHEME,
                        1, MerkleCommitmentStatus.ANCHORED, "tx-1", FIXED_NOW, FIXED_NOW, List.of("ev-1"))
        ));
        when(merkleService.getProof(root, "ev-1")).thenReturn(
                new MerkleProofResponse(root, "ev-1", sha256, leafHash, 0, 1,
                        "SHA-256", MerkleTreeBuilder.TREE_SCHEME, List.of(), FIXED_NOW)
        );

        SignatureVerificationPort sigPort = env -> new VerificationStageResult(VerificationStageStatus.PASSED, "Valid ML-DSA-65");
        BlockchainAnchorReader anchorPort = (r, tx) -> new VerificationStageResult(VerificationStageStatus.PASSED, "Anchored on Fabric");

        EvidenceVerificationServiceImpl service = new EvidenceVerificationServiceImpl(
                evidenceRepository, storageService, canonicalJsonService, hashingService,
                merkleService, proofVerifier, sigPort, anchorPort,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        VerificationReportResponse report = service.verifyEvidence("ev-1");

        assertThat(report.overallStatus()).isEqualTo(OverallVerificationStatus.VERIFIED_FULL);
    }

    @Test
    void returnsPartialWhenEvidenceIsNotYetCommittedToMerkleTree() {
        when(evidenceRepository.findById("ev-1")).thenReturn(Optional.of(record));
        when(storageService.download(record.getObjectBucket(), record.getObjectKey())).thenReturn(canonicalBytes);
        when(merkleService.getCommitmentByEvidenceId("ev-1")).thenReturn(Optional.empty());

        EvidenceVerificationServiceImpl service = new EvidenceVerificationServiceImpl(
                evidenceRepository, storageService, canonicalJsonService, hashingService,
                merkleService, proofVerifier,
                new UnavailableSignatureVerificationAdapter(),
                new UnavailableBlockchainAnchorAdapter(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        VerificationReportResponse report = service.verifyEvidence("ev-1");

        assertThat(report.overallStatus()).isEqualTo(OverallVerificationStatus.PARTIAL);
        assertThat(report.stages().get("sha256Integrity").status()).isEqualTo(VerificationStageStatus.PASSED);
        assertThat(report.stages().get("merkleInclusion").status()).isEqualTo(VerificationStageStatus.NOT_COMMITTED);
    }

    @Test
    void returnsFailedWhenMinioObjectIsTampered() {
        when(evidenceRepository.findById("ev-1")).thenReturn(Optional.of(record));
        when(storageService.download(record.getObjectBucket(), record.getObjectKey()))
                .thenReturn("{\"tampered\":true}".getBytes(StandardCharsets.UTF_8));
        when(merkleService.getCommitmentByEvidenceId("ev-1")).thenReturn(Optional.empty());

        EvidenceVerificationServiceImpl service = new EvidenceVerificationServiceImpl(
                evidenceRepository, storageService, canonicalJsonService, hashingService,
                merkleService, proofVerifier,
                new UnavailableSignatureVerificationAdapter(),
                new UnavailableBlockchainAnchorAdapter(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        VerificationReportResponse report = service.verifyEvidence("ev-1");

        assertThat(report.overallStatus()).isEqualTo(OverallVerificationStatus.FAILED);
        assertThat(report.stages().get("sha256Integrity").status()).isEqualTo(VerificationStageStatus.FAILED);
    }

    @Test
    void returnsFailedAndSkipsDownstreamStagesWhenRetrievalFails() {
        when(evidenceRepository.findById("ev-1")).thenReturn(Optional.of(record));
        when(storageService.download(anyString(), anyString()))
                .thenThrow(new ResourceNotFoundException("Object missing"));

        EvidenceVerificationServiceImpl service = new EvidenceVerificationServiceImpl(
                evidenceRepository, storageService, canonicalJsonService, hashingService,
                merkleService, proofVerifier,
                new UnavailableSignatureVerificationAdapter(),
                new UnavailableBlockchainAnchorAdapter(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        VerificationReportResponse report = service.verifyEvidence("ev-1");

        assertThat(report.overallStatus()).isEqualTo(OverallVerificationStatus.FAILED);
        assertThat(report.stages().get("retrieval").status()).isEqualTo(VerificationStageStatus.FAILED);
        assertThat(report.stages().get("sha256Integrity").status()).isEqualTo(VerificationStageStatus.SKIPPED);
        assertThat(report.stages().get("merkleInclusion").status()).isEqualTo(VerificationStageStatus.SKIPPED);
    }

    @Test
    void throwsNotFoundWhenEvidenceRecordDoesNotExist() {
        when(evidenceRepository.findById("missing")).thenReturn(Optional.empty());
        EvidenceVerificationServiceImpl service = new EvidenceVerificationServiceImpl(
                evidenceRepository, storageService, canonicalJsonService, hashingService,
                merkleService, proofVerifier,
                new UnavailableSignatureVerificationAdapter(),
                new UnavailableBlockchainAnchorAdapter(),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );

        assertThatThrownBy(() -> service.verifyEvidence("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
