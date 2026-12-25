package com.quantumtrace.backend.blockchain.service;

import com.quantumtrace.backend.blockchain.dto.FabricTransactionResult;

import java.time.LocalDate;

// Integration interface for Hyperledger Fabric Gateway Java client (Milestone 4).
public interface FabricGatewayService {

    FabricTransactionResult createBatch(
            String batchId,
            String medicineName,
            String manufacturerId,
            int quantity,
            LocalDate manufacturingDate,
            LocalDate expiryDate,
            String eventId,
            String evidenceId,
            String evidenceHash
    );

    FabricTransactionResult transferBatch(
            String batchId,
            String eventId,
            String fromOrg,
            String toOrg,
            int quantity,
            String evidenceId,
            String evidenceHash
    );

    FabricTransactionResult confirmReceipt(
            String batchId,
            String eventId,
            String receiverOrg,
            String evidenceId,
            String evidenceHash
    );
}

