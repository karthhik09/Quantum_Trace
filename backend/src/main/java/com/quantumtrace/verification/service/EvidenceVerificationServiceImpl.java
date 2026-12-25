package com.quantumtrace.verification.service;

import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.EvidenceRecord;
import com.quantumtrace.evidence.repository.EvidenceRecordRepository;
import com.quantumtrace.evidence.service.CanonicalJsonService;
import com.quantumtrace.evidence.service.HashingService;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.api.dto.MerkleProofResponse;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.service.MerkleProofVerifier;
import com.quantumtrace.merkle.service.MerkleService;
import com.quantumtrace.storage.service.ObjectStorageService;
import com.quantumtrace.verification.api.dto.OverallVerificationStatus;
import com.quantumtrace.verification.api.dto.VerificationReportResponse;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;
import com.quantumtrace.verification.port.BlockchainAnchorReader;
import com.quantumtrace.verification.port.SignatureVerificationPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class EvidenceVerificationServiceImpl implements EvidenceVerificationService {

    private final EvidenceRecordRepository evidenceRepository;
    private final ObjectStorageService objectStorageService;
    private final CanonicalJsonService canonicalJsonService;
    private final HashingService hashingService;
    private final MerkleService merkleService;
    private final MerkleProofVerifier merkleProofVerifier;
    private final SignatureVerificationPort signatureVerificationPort;
    private final BlockchainAnchorReader blockchainAnchorReader;
    private final Clock clock;

    @Autowired
    public EvidenceVerificationServiceImpl(
            EvidenceRecordRepository evidenceRepository,
            ObjectStorageService objectStorageService,
            CanonicalJsonService canonicalJsonService,
            HashingService hashingService,
            MerkleService merkleService,
            MerkleProofVerifier merkleProofVerifier,
            SignatureVerificationPort signatureVerificationPort,
            BlockchainAnchorReader blockchainAnchorReader
    ) {
        this(
                evidenceRepository, objectStorageService, canonicalJsonService, hashingService,
                merkleService, merkleProofVerifier, signatureVerificationPort, blockchainAnchorReader,
                Clock.systemUTC()
        );
    }

    EvidenceVerificationServiceImpl(
            EvidenceRecordRepository evidenceRepository,
            ObjectStorageService objectStorageService,
            CanonicalJsonService canonicalJsonService,
            HashingService hashingService,
            MerkleService merkleService,
            MerkleProofVerifier merkleProofVerifier,
            SignatureVerificationPort signatureVerificationPort,
            BlockchainAnchorReader blockchainAnchorReader,
            Clock clock
    ) {
        this.evidenceRepository = evidenceRepository;
        this.objectStorageService = objectStorageService;
        this.canonicalJsonService = canonicalJsonService;
        this.hashingService = hashingService;
        this.merkleService = merkleService;
        this.merkleProofVerifier = merkleProofVerifier;
        this.signatureVerificationPort = signatureVerificationPort;
        this.blockchainAnchorReader = blockchainAnchorReader;
        this.clock = clock;
    }

    @Override
    public VerificationReportResponse verifyEvidence(String evidenceId) {
        if (evidenceId == null || evidenceId.isBlank()) {
            throw new IllegalArgumentException("evidenceId must not be blank");
        }

        EvidenceRecord record = evidenceRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found: " + evidenceId));

        Map<String, VerificationStageResult> stages = new LinkedHashMap<>();
        String calculatedHash = null;
        String merkleRoot = null;
        String blockchainTxId = null;

        // Stage 1: Retrieval from object storage
        byte[] storedBytes;
        try {
            storedBytes = objectStorageService.download(record.getObjectBucket(), record.getObjectKey());
            stages.put("retrieval", new VerificationStageResult(
                    VerificationStageStatus.PASSED,
                    "Retrieved " + storedBytes.length + " bytes from " + record.getObjectBucket()
            ));
        } catch (RuntimeException ex) {
            stages.put("retrieval", new VerificationStageResult(VerificationStageStatus.FAILED, ex.getMessage()));
            stages.put("canonicalization", skipped("Retrieval failed"));
            stages.put("sha256Integrity", skipped("Retrieval failed"));
            stages.put("merkleInclusion", skipped("Retrieval failed"));
            stages.put("rootConsistency", skipped("Retrieval failed"));
            stages.put("signatureCheck", skipped("Retrieval failed"));
            stages.put("blockchainAnchor", skipped("Retrieval failed"));
            return buildReport(record, null, null, null, stages);
        }

        // Stage 2: Canonicalization check (RFC 8785)
        EvidenceEnvelope envelope = null;
        try {
            envelope = canonicalJsonService.deserialize(storedBytes, EvidenceEnvelope.class);
            byte[] reCanonicalized = canonicalJsonService.canonicalizeToUtf8(envelope);
            if (Arrays.equals(storedBytes, reCanonicalized)) {
                stages.put("canonicalization", new VerificationStageResult(
                        VerificationStageStatus.PASSED,
                        "Stored object matches RFC 8785 (JCS) canonical UTF-8 representation"
                ));
            } else {
                stages.put("canonicalization", new VerificationStageResult(
                        VerificationStageStatus.FAILED,
                        "Stored object bytes differ from re-canonicalized RFC 8785 (JCS) representation"
                ));
            }
        } catch (RuntimeException ex) {
            stages.put("canonicalization", new VerificationStageResult(VerificationStageStatus.FAILED, ex.getMessage()));
        }

        // Stage 3: SHA-256 integrity check over retrieved bytes
        calculatedHash = hashingService.sha256Hex(storedBytes);
        boolean shaMatches = calculatedHash.equals(record.getSha256Hash());
        if (shaMatches) {
            stages.put("sha256Integrity", new VerificationStageResult(
                    VerificationStageStatus.PASSED,
                    "Computed SHA-256 matches stored digest"
            ));
        } else {
            stages.put("sha256Integrity", new VerificationStageResult(
                    VerificationStageStatus.FAILED,
                    "Expected SHA-256 " + record.getSha256Hash() + " but computed " + calculatedHash
            ));
        }

        // Stage 4 & 5: Merkle inclusion proof and root consistency
        Optional<MerkleCommitmentResponse> commitmentOpt = merkleService.getCommitmentByEvidenceId(evidenceId);
        if (commitmentOpt.isEmpty()) {
            stages.put("merkleInclusion", new VerificationStageResult(
                    VerificationStageStatus.NOT_COMMITTED,
                    "Evidence has not been committed to a Merkle tree yet"
            ));
            stages.put("rootConsistency", new VerificationStageResult(
                    VerificationStageStatus.NOT_COMMITTED,
                    "No committed Merkle root exists for this evidence yet"
            ));
            stages.put("blockchainAnchor", new VerificationStageResult(
                    VerificationStageStatus.NOT_COMMITTED,
                    "Evidence has no Merkle root to verify on Hyperledger Fabric"
            ));
        } else {
            MerkleCommitmentResponse commitment = commitmentOpt.get();
            merkleRoot = commitment.merkleRoot();
            blockchainTxId = commitment.blockchainTxId();

            try {
                MerkleProofResponse proof = merkleService.getProof(merkleRoot, evidenceId);
                boolean proofValid = merkleProofVerifier.verifyProof(calculatedHash, proof.merkleRoot(), proof.proofSteps());
                if (proofValid) {
                    stages.put("merkleInclusion", new VerificationStageResult(
                            VerificationStageStatus.PASSED,
                            "Merkle inclusion proof verified against root " + proof.merkleRoot()
                    ));
                } else {
                    stages.put("merkleInclusion", new VerificationStageResult(
                            VerificationStageStatus.FAILED,
                            "Merkle inclusion proof verification failed for calculated SHA-256"
                    ));
                }

                boolean rootConsistent = merkleRoot.equals(proof.merkleRoot())
                        && record.getSha256Hash().equals(proof.evidenceSha256());
                if (rootConsistent) {
                    stages.put("rootConsistency", new VerificationStageResult(
                            VerificationStageStatus.PASSED,
                            "Proof root and leaf digest match persisted Merkle commitment"
                    ));
                } else {
                    stages.put("rootConsistency", new VerificationStageResult(
                            VerificationStageStatus.FAILED,
                            "Proof root or leaf digest diverges from persisted Merkle commitment"
                    ));
                }
            } catch (RuntimeException ex) {
                stages.put("merkleInclusion", new VerificationStageResult(VerificationStageStatus.FAILED, ex.getMessage()));
                stages.put("rootConsistency", new VerificationStageResult(VerificationStageStatus.FAILED, ex.getMessage()));
            }

            // Stage 7: Blockchain commitment consistency (via Developer 1 port)
            if (commitment.status() == MerkleCommitmentStatus.ANCHORED) {
                stages.put("blockchainAnchor", blockchainAnchorReader.verifyAnchoredRoot(merkleRoot, blockchainTxId));
            } else {
                VerificationStageResult anchorCheck = blockchainAnchorReader.verifyAnchoredRoot(merkleRoot, null);
                if (anchorCheck.status() == VerificationStageStatus.UNAVAILABLE) {
                    stages.put("blockchainAnchor", anchorCheck);
                } else if (anchorCheck.status() == VerificationStageStatus.PASSED) {
                    stages.put("blockchainAnchor", anchorCheck);
                } else {
                    stages.put("blockchainAnchor", new VerificationStageResult(
                            VerificationStageStatus.NOT_ANCHORED,
                            "Merkle commitment exists off-chain but is not yet anchored on Hyperledger Fabric"
                    ));
                }
            }
        }

        // Stage 6: Signature verification (via Developer 1 port)
        if (envelope == null) {
            stages.put("signatureCheck", skipped("Envelope could not be deserialized"));
        } else {
            stages.put("signatureCheck", signatureVerificationPort.verifySignature(envelope));
        }

        return buildReport(record, calculatedHash, merkleRoot, blockchainTxId, stages);
    }

    private VerificationReportResponse buildReport(
            EvidenceRecord record,
            String calculatedHash,
            String merkleRoot,
            String blockchainTxId,
            Map<String, VerificationStageResult> stages
    ) {
        OverallVerificationStatus overall = determineOverallStatus(stages);
        return new VerificationReportResponse(
                record.getEvidenceId(),
                overall,
                record.getSha256Hash(),
                calculatedHash,
                merkleRoot,
                blockchainTxId,
                stages,
                Instant.now(clock)
        );
    }

    private OverallVerificationStatus determineOverallStatus(Map<String, VerificationStageResult> stages) {
        boolean anyFailed = stages.values().stream()
                .anyMatch(result -> result.status() == VerificationStageStatus.FAILED);
        if (anyFailed) {
            return OverallVerificationStatus.FAILED;
        }

        boolean allPassed = stages.values().stream()
                .allMatch(result -> result.status() == VerificationStageStatus.PASSED);
        if (allPassed) {
            return OverallVerificationStatus.VERIFIED_FULL;
        }

        boolean offchainPassed = isPassed(stages, "retrieval")
                && isPassed(stages, "canonicalization")
                && isPassed(stages, "sha256Integrity")
                && isPassed(stages, "merkleInclusion")
                && isPassed(stages, "rootConsistency");
        if (offchainPassed) {
            return OverallVerificationStatus.VERIFIED_OFFCHAIN_ONLY;
        }

        return OverallVerificationStatus.PARTIAL;
    }

    private boolean isPassed(Map<String, VerificationStageResult> stages, String key) {
        VerificationStageResult result = stages.get(key);
        return result != null && result.status() == VerificationStageStatus.PASSED;
    }

    private VerificationStageResult skipped(String reason) {
        return new VerificationStageResult(VerificationStageStatus.SKIPPED, reason);
    }
}
