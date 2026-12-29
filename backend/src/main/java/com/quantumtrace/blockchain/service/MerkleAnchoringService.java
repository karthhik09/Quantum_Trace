package com.quantumtrace.blockchain.service;

import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import com.quantumtrace.blockchain.dto.MerkleAnchorBatchResponse;
import com.quantumtrace.blockchain.exception.FabricException;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.domain.MerkleCommitment;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.domain.MerkleLeaf;
import com.quantumtrace.merkle.repository.MerkleCommitmentRepository;
import com.quantumtrace.merkle.repository.MerkleLeafRepository;
import com.quantumtrace.merkle.service.MerkleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

// Anchors sealed Merkle roots on Hyperledger Fabric and records the committed transaction ID.
@Slf4j
@Service
@RequiredArgsConstructor
public class MerkleAnchoringService {

    private final MerkleService merkleService;
    private final MerkleCommitmentRepository commitmentRepository;
    private final MerkleLeafRepository leafRepository;
    private final FabricGatewayService fabricGatewayService;

    public MerkleAnchorBatchResponse anchorPendingCommitments() {
        List<MerkleCommitmentResponse> pending = merkleService.getPendingCommitments();
        List<MerkleCommitmentResponse> anchored = new ArrayList<>();
        List<MerkleAnchorBatchResponse.AnchorFailure> failed = new ArrayList<>();

        for (MerkleCommitmentResponse commitment : pending) {
            try {
                anchored.add(submitOrReconcile(commitment.merkleRoot(), commitment.leafCount()));
            } catch (Exception e) {
                log.error("Failed to anchor Merkle root {}: {}", commitment.merkleRoot(), e.getMessage());
                failed.add(new MerkleAnchorBatchResponse.AnchorFailure(commitment.merkleRoot(), e.getMessage()));
            }
        }
        return new MerkleAnchorBatchResponse(anchored, failed);
    }

    public MerkleCommitmentResponse anchorRoot(String merkleRoot) {
        MerkleCommitment commitment = commitmentRepository.findByMerkleRoot(merkleRoot)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Merkle commitment not found for root: " + merkleRoot
                ));

        // Return existing anchored record idempotently instead of failing with 404.
        if (commitment.getStatus() == MerkleCommitmentStatus.ANCHORED) {
            List<String> evidenceIds = leafRepository.findByCommitmentIdOrderByLeafIndexAsc(commitment.getId())
                    .stream()
                    .map(MerkleLeaf::getEvidenceId)
                    .toList();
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

        return submitOrReconcile(commitment.getMerkleRoot(), commitment.getLeafCount());
    }

    private MerkleCommitmentResponse submitOrReconcile(String merkleRoot, int leafCount) {
        FabricTransactionResult tx = fabricGatewayService.commitMerkleRoot(merkleRoot, leafCount);
        if (tx.committed()) {
            return merkleService.markAnchored(merkleRoot, tx.transactionId());
        }

        String statusMessage = tx.statusMessage() == null ? "Fabric commit failed" : tx.statusMessage();
        if (statusMessage.toLowerCase().contains("already committed")) {
            // Reconcile local DB if a previous attempt committed on Fabric before a DB error.
            String existingTxId = fabricGatewayService.findMerkleCommitmentTxId(merkleRoot);
            if (existingTxId != null && !existingTxId.isBlank()) {
                log.info("Reconciled already-committed Merkle root {} with Fabric txId={}", merkleRoot, existingTxId);
                return merkleService.markAnchored(merkleRoot, existingTxId);
            }
        }

        throw new FabricException("Merkle root was not committed on Fabric: " + statusMessage);
    }
}
