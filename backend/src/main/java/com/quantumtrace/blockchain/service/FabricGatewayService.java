package com.quantumtrace.blockchain.service;

import com.quantumtrace.blockchain.dto.FabricTransactionResult;

import java.time.LocalDate;

// Integration interface for Hyperledger Fabric Gateway Java client.
public interface FabricGatewayService {

    FabricTransactionResult createBatch(
            String batchId,
            String medicineName,
            String manufacturerId,
            int quantity,
            LocalDate manufacturingDate,
            LocalDate expiryDate,
            String eventId,
            String keyId,
            String evidenceId,
            String evidenceHash
    );

    FabricTransactionResult transferBatch(
            String batchId,
            String eventId,
            String fromOrg,
            String toOrg,
            int quantity,
            String keyId,
            String evidenceId,
            String evidenceHash
    );

    FabricTransactionResult confirmReceipt(
            String batchId,
            String eventId,
            String receiverOrg,
            String keyId,
            String evidenceId,
            String evidenceHash
    );

    FabricTransactionResult commitMerkleRoot(String merkleRoot, int batchSize);

    // Optional lookup used to reconcile a root that already exists on Fabric after a local DB failure.
    default String findMerkleCommitmentTxId(String merkleRoot) {
        return null;
    }
}
