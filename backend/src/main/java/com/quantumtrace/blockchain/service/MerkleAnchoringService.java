package com.quantumtrace.blockchain.service;

import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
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
    private final FabricGatewayService fabricGatewayService;

    public List<MerkleCommitmentResponse> anchorPendingCommitments() {
        List<MerkleCommitmentResponse> pending = merkleService.getPendingCommitments();
        List<MerkleCommitmentResponse> anchored = new ArrayList<>();

        for (MerkleCommitmentResponse commitment : pending) {
            try {
                FabricTransactionResult tx = fabricGatewayService.commitMerkleRoot(
                        commitment.merkleRoot(),
                        commitment.leafCount()
                );
                if (!tx.committed()) {
                    log.warn("Merkle root {} was not committed on Fabric: {}",
                            commitment.merkleRoot(), tx.statusMessage());
                    continue;
                }
                anchored.add(merkleService.markAnchored(commitment.merkleRoot(), tx.transactionId()));
            } catch (Exception e) {
                log.error("Failed to anchor Merkle root {}: {}", commitment.merkleRoot(), e.getMessage());
            }
        }
        return anchored;
    }

    public MerkleCommitmentResponse anchorRoot(String merkleRoot) {
        MerkleCommitmentResponse pending = merkleService.getPendingCommitments().stream()
                .filter(c -> c.merkleRoot().equals(merkleRoot))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Pending Merkle commitment not found for root: " + merkleRoot
                ));

        FabricTransactionResult tx = fabricGatewayService.commitMerkleRoot(
                pending.merkleRoot(),
                pending.leafCount()
        );
        if (!tx.committed()) {
            throw new IllegalStateException(
                    "Merkle root was not committed on Fabric: " + tx.statusMessage()
            );
        }
        return merkleService.markAnchored(pending.merkleRoot(), tx.transactionId());
    }
}

