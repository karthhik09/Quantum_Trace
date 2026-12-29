package com.quantumtrace.blockchain.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;
import com.quantumtrace.verification.port.BlockchainAnchorReader;
import lombok.extern.slf4j.Slf4j;
import org.hyperledger.fabric.client.Contract;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

// Reads anchored Merkle roots from Hyperledger Fabric for verification.
// Expects a GetMerkleCommitment(merkleRoot) query function on the deployed chaincode.
@Slf4j
@Primary
@Component
@ConditionalOnProperty(name = "quantumtrace.fabric.enabled", havingValue = "true")
public class FabricBlockchainAnchorReader implements BlockchainAnchorReader {

    private final Contract contract;
    private final ObjectMapper objectMapper;

    public FabricBlockchainAnchorReader(Contract contract, ObjectMapper objectMapper) {
        this.contract = contract;
        this.objectMapper = objectMapper;
    }

    @Override
    public VerificationStageResult verifyAnchoredRoot(String merkleRoot, String expectedTxId) {
        if (merkleRoot == null || merkleRoot.isBlank()) {
            return new VerificationStageResult(VerificationStageStatus.NOT_COMMITTED, "Merkle root is empty");
        }

        try {
            byte[] raw = contract.evaluateTransaction("GetMerkleCommitment", merkleRoot);
            if (raw == null || raw.length == 0) {
                return new VerificationStageResult(
                        VerificationStageStatus.FAILED,
                        "Merkle root not found on Hyperledger Fabric: " + merkleRoot
                );
            }

            JsonNode node = objectMapper.readTree(new String(raw, StandardCharsets.UTF_8));
            String ledgerRoot = node.path("merkleRoot").asText("");
            String ledgerTxId = node.path("txId").asText("");

            if (!merkleRoot.equals(ledgerRoot)) {
                return new VerificationStageResult(
                        VerificationStageStatus.FAILED,
                        "Ledger Merkle root mismatch for " + merkleRoot
                );
            }

            if (expectedTxId != null && !expectedTxId.isBlank() && !expectedTxId.equals(ledgerTxId)) {
                return new VerificationStageResult(
                        VerificationStageStatus.FAILED,
                        "Ledger transaction ID mismatch: expected " + expectedTxId + ", found " + ledgerTxId
                );
            }

            return new VerificationStageResult(
                    VerificationStageStatus.PASSED,
                    "Merkle root anchored on Fabric (txId=" + ledgerTxId + ")"
            );
        } catch (Exception e) {
            String message = e.getMessage() == null ? "" : e.getMessage();
            if (message.toLowerCase().contains("merkle commitment not found")) {
                return new VerificationStageResult(
                        VerificationStageStatus.FAILED,
                        "Merkle root not found on Hyperledger Fabric: " + merkleRoot
                );
            }
            log.warn("Failed to verify Merkle root {} on Fabric: {}", merkleRoot, message);
            return new VerificationStageResult(
                    VerificationStageStatus.UNAVAILABLE,
                    "Hyperledger Fabric lookup failed: " + message
            );
        }
    }
}

