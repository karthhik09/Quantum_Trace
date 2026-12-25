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
import com.quantumtrace.merkle.domain.MerkleProofStep;
import com.quantumtrace.merkle.repository.MerkleCommitmentRepository;
import com.quantumtrace.merkle.repository.MerkleLeafRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MerkleServiceImpl implements MerkleService {

    private static final Logger log = LoggerFactory.getLogger(MerkleServiceImpl.class);
    private static final int DEFAULT_MAX_LEAVES = 1000;

    private final EvidenceRecordRepository evidenceRepository;
    private final MerkleCommitmentRepository commitmentRepository;
    private final MerkleLeafRepository leafRepository;
    private final MerkleTreeBuilder treeBuilder;
    private final Clock clock;

    @Autowired
    public MerkleServiceImpl(
            EvidenceRecordRepository evidenceRepository,
            MerkleCommitmentRepository commitmentRepository,
            MerkleLeafRepository leafRepository,
            MerkleTreeBuilder treeBuilder
    ) {
        this(evidenceRepository, commitmentRepository, leafRepository, treeBuilder, Clock.systemUTC());
    }

    MerkleServiceImpl(
            EvidenceRecordRepository evidenceRepository,
            MerkleCommitmentRepository commitmentRepository,
            MerkleLeafRepository leafRepository,
            MerkleTreeBuilder treeBuilder,
            Clock clock
    ) {
        this.evidenceRepository = evidenceRepository;
        this.commitmentRepository = commitmentRepository;
        this.leafRepository = leafRepository;
        this.treeBuilder = treeBuilder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public MerkleCommitmentResponse commitPendingEvidence(MerkleCommitRequest request) {
        MerkleCommitRequest effectiveRequest = request != null ? request : MerkleCommitRequest.empty();
        String batchId = (effectiveRequest.batchId() == null || effectiveRequest.batchId().isBlank())
                ? null
                : effectiveRequest.batchId().trim();
        int maxLeaves = effectiveRequest.maxLeaves() != null ? effectiveRequest.maxLeaves() : DEFAULT_MAX_LEAVES;

        List<EvidenceRecord> eligible = evidenceRepository.findEligibleForMerkleCommit(
                StorageStatus.STORED, batchId, PageRequest.of(0, maxLeaves)
        );
        if (eligible.isEmpty()) {
            throw new ConflictException("No eligible uncommitted evidence records found for Merkle commit");
        }

        List<String> leafHashes = eligible.stream()
                .map(record -> treeBuilder.computeLeafHash(record.getSha256Hash()))
                .toList();
        String merkleRoot = treeBuilder.computeRootFromLeafHashes(leafHashes);

        if (commitmentRepository.findByMerkleRoot(merkleRoot).isPresent()) {
            throw new ConflictException("Merkle root already committed: " + merkleRoot);
        }

        String commitmentId = UUID.randomUUID().toString();
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        MerkleCommitment commitment = new MerkleCommitment(
                commitmentId,
                merkleRoot,
                MerkleTreeBuilder.HASH_ALGORITHM,
                MerkleTreeBuilder.TREE_SCHEME,
                eligible.size(),
                MerkleCommitmentStatus.COMMITTED,
                now
        );
        commitmentRepository.save(commitment);

        List<MerkleLeaf> leaves = new ArrayList<>(eligible.size());
        List<String> evidenceIds = new ArrayList<>(eligible.size());
        for (int i = 0; i < eligible.size(); i++) {
            EvidenceRecord record = eligible.get(i);
            leaves.add(new MerkleLeaf(
                    UUID.randomUUID().toString(),
                    commitmentId,
                    record.getEvidenceId(),
                    i,
                    record.getSha256Hash(),
                    leafHashes.get(i)
            ));
            evidenceIds.add(record.getEvidenceId());
        }
        leafRepository.saveAll(leaves);

        log.info("Committed Merkle root '{}' covering {} evidence records (commitmentId={})",
                merkleRoot, eligible.size(), commitmentId);
        return toCommitmentResponse(commitment, evidenceIds);
    }

    @Override
    @Transactional(readOnly = true)
    public MerkleProofResponse getProof(String merkleRoot, String evidenceId) {
        if (merkleRoot == null || merkleRoot.isBlank()) {
            throw new IllegalArgumentException("merkleRoot must not be blank");
        }
        if (evidenceId == null || evidenceId.isBlank()) {
            throw new IllegalArgumentException("evidenceId must not be blank");
        }

        MerkleCommitment commitment = commitmentRepository.findByMerkleRoot(merkleRoot)
                .orElseThrow(() -> new ResourceNotFoundException("Merkle commitment not found for root: " + merkleRoot));

        List<MerkleLeaf> leaves = leafRepository.findByCommitmentIdOrderByLeafIndexAsc(commitment.getId());
        MerkleLeaf targetLeaf = leaves.stream()
                .filter(leaf -> leaf.getEvidenceId().equals(evidenceId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Evidence '" + evidenceId + "' not found in Merkle commitment '" + merkleRoot + "'"
                ));

        List<String> leafHashes = leaves.stream().map(MerkleLeaf::getLeafHash).toList();
        List<MerkleProofStep> steps = treeBuilder.generateProof(leafHashes, targetLeaf.getLeafIndex());

        return new MerkleProofResponse(
                commitment.getMerkleRoot(),
                targetLeaf.getEvidenceId(),
                targetLeaf.getEvidenceSha256(),
                targetLeaf.getLeafHash(),
                targetLeaf.getLeafIndex(),
                leaves.size(),
                commitment.getHashAlgorithm(),
                commitment.getTreeScheme(),
                steps,
                commitment.getCommittedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MerkleCommitmentResponse> getCommitmentByEvidenceId(String evidenceId) {
        return leafRepository.findByEvidenceId(evidenceId)
                .flatMap(leaf -> commitmentRepository.findById(leaf.getCommitmentId()))
                .map(commitment -> toCommitmentResponse(commitment, List.of(evidenceId)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<MerkleCommitmentResponse> getPendingCommitments() {
        return commitmentRepository.findByStatusOrderByCommittedAtAsc(MerkleCommitmentStatus.COMMITTED).stream()
                .map(commitment -> {
                    List<String> evidenceIds = leafRepository.findByCommitmentIdOrderByLeafIndexAsc(commitment.getId())
                            .stream()
                            .map(MerkleLeaf::getEvidenceId)
                            .toList();
                    return toCommitmentResponse(commitment, evidenceIds);
                })
                .toList();
    }

    @Override
    @Transactional
    public MerkleCommitmentResponse markAnchored(String merkleRoot, String blockchainTxId) {
        if (blockchainTxId == null || blockchainTxId.isBlank()) {
            throw new IllegalArgumentException("blockchainTxId must not be blank");
        }
        MerkleCommitment commitment = commitmentRepository.findByMerkleRoot(merkleRoot)
                .orElseThrow(() -> new ResourceNotFoundException("Merkle commitment not found for root: " + merkleRoot));

        commitment.markAnchored(blockchainTxId.trim(), Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
        MerkleCommitment saved = commitmentRepository.save(commitment);
        List<String> evidenceIds = leafRepository.findByCommitmentIdOrderByLeafIndexAsc(saved.getId())
                .stream()
                .map(MerkleLeaf::getEvidenceId)
                .toList();
        return toCommitmentResponse(saved, evidenceIds);
    }

    private MerkleCommitmentResponse toCommitmentResponse(MerkleCommitment commitment, List<String> evidenceIds) {
        return new MerkleCommitmentResponse(
                commitment.getId(),
                commitment.getMerkleRoot(),
                commitment.getHashAlgorithm(),
                commitment.getTreeScheme(),
                commitment.getLeafCount(),
                commitment.getStatus(),
                commitment.getBlockchainTxId(),
                commitment.getCommittedAt(),
                commitment.getAnchoredAt(),
                evidenceIds
        );
    }
}
