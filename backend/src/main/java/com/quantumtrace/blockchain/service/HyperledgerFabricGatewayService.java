package com.quantumtrace.blockchain.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import lombok.extern.slf4j.Slf4j;
import org.hyperledger.fabric.client.Contract;
import org.hyperledger.fabric.client.EndorseException;
import org.hyperledger.fabric.client.Proposal;
import org.hyperledger.fabric.client.Status;
import org.hyperledger.fabric.client.SubmittedTransaction;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

// Real Hyperledger Fabric Gateway implementation replacing StubFabricGatewayService
// when quantumtrace.fabric.enabled=true.
@Slf4j
@Primary
@Service
@ConditionalOnProperty(name = "quantumtrace.fabric.enabled", havingValue = "true")
public class HyperledgerFabricGatewayService implements FabricGatewayService {

    private final Contract contract;
    private final ObjectMapper objectMapper;

    public HyperledgerFabricGatewayService(Contract contract, ObjectMapper objectMapper) {
        this.contract = contract;
        this.objectMapper = objectMapper;
    }

    @Override
    public FabricTransactionResult createBatch(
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
    ) {
        return submit(
                "CreateBatch",
                batchId,
                medicineName,
                manufacturerId,
                String.valueOf(quantity),
                manufacturingDate.toString(),
                expiryDate.toString(),
                eventId,
                keyId,
                evidenceId,
                evidenceHash
        );
    }

    @Override
    public FabricTransactionResult transferBatch(
            String batchId,
            String eventId,
            String fromOrg,
            String toOrg,
            int quantity,
            String keyId,
            String evidenceId,
            String evidenceHash
    ) {
        return submit(
                "TransferBatch",
                batchId,
                eventId,
                fromOrg,
                toOrg,
                String.valueOf(quantity),
                keyId,
                evidenceId,
                evidenceHash
        );
    }

    @Override
    public FabricTransactionResult confirmReceipt(
            String batchId,
            String eventId,
            String receiverOrg,
            String keyId,
            String evidenceId,
            String evidenceHash
    ) {
        return submit(
                "ConfirmReceipt",
                batchId,
                eventId,
                receiverOrg,
                keyId,
                evidenceId,
                evidenceHash
        );
    }

    @Override
    public FabricTransactionResult commitMerkleRoot(String merkleRoot, int batchSize) {
        return submit("CommitMerkleRoot", merkleRoot, String.valueOf(batchSize));
    }

    @Override
    public String findMerkleCommitmentTxId(String merkleRoot) {
        try {
            byte[] raw = contract.evaluateTransaction("GetMerkleCommitment", merkleRoot);
            if (raw == null || raw.length == 0) {
                return null;
            }
            JsonNode node = objectMapper.readTree(new String(raw, StandardCharsets.UTF_8));
            String txId = node.path("txId").asText("");
            return txId.isBlank() ? null : txId;
        } catch (Exception e) {
            log.warn("Could not look up existing Fabric commitment for root {}: {}", merkleRoot, e.getMessage());
            return null;
        }
    }

    private FabricTransactionResult submit(String fn, String... args) {
        try {
            Proposal proposal = contract.newProposal(fn)
                    .addArguments(args)
                    .build();
            SubmittedTransaction tx = proposal.endorse().submitAsync();
            Status status = tx.getStatus();
            boolean committed = status.isSuccessful();
            return new FabricTransactionResult(
                    status.getTransactionId(),
                    committed,
                    committed ? "COMMITTED" : "FAILED_" + status.getCode()
            );
        } catch (EndorseException e) {
            log.error("Fabric transaction {} failed: {}", fn, e.getMessage());
            return new FabricTransactionResult(null, false, e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected Fabric error during {}: {}", fn, e.getMessage(), e);
            return new FabricTransactionResult(null, false, "FABRIC_ERROR: " + e.getMessage());
        }
    }
}

