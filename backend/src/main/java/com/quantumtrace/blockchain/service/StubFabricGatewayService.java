package com.quantumtrace.blockchain.service;

import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.UUID;

// Temporary stub until Hyperledger Fabric Gateway Java client is enabled.
// Registered via IntegrationStubsConfig to avoid @ConditionalOnMissingBean ordering issues.
@Slf4j
public class StubFabricGatewayService implements FabricGatewayService {

    @Override
    public FabricTransactionResult createBatch(
            String batchId, String medicineName, String manufacturerId, int quantity,
            LocalDate manufacturingDate, LocalDate expiryDate, String eventId,
            String keyId, String evidenceId, String evidenceHash
    ) {
        String txId = "STUB-TX-" + UUID.randomUUID().toString().substring(0, 8);
        log.warn("Using STUB FabricGatewayService for createBatch batchId={} keyId={} txId={}", batchId, keyId, txId);
        return new FabricTransactionResult(txId, true, "STUB_COMMITTED");
    }

    @Override
    public FabricTransactionResult transferBatch(
            String batchId, String eventId, String fromOrg, String toOrg,
            int quantity, String keyId, String evidenceId, String evidenceHash
    ) {
        String txId = "STUB-TX-" + UUID.randomUUID().toString().substring(0, 8);
        log.warn("Using STUB FabricGatewayService for transferBatch batchId={} keyId={} txId={}", batchId, keyId, txId);
        return new FabricTransactionResult(txId, true, "STUB_COMMITTED");
    }

    @Override
    public FabricTransactionResult confirmReceipt(
            String batchId, String eventId, String receiverOrg,
            String keyId, String evidenceId, String evidenceHash
    ) {
        String txId = "STUB-TX-" + UUID.randomUUID().toString().substring(0, 8);
        log.warn("Using STUB FabricGatewayService for confirmReceipt batchId={} keyId={} txId={}", batchId, keyId, txId);
        return new FabricTransactionResult(txId, true, "STUB_COMMITTED");
    }

    @Override
    public FabricTransactionResult commitMerkleRoot(String merkleRoot, int batchSize) {
        String txId = "STUB-TX-" + UUID.randomUUID().toString().substring(0, 8);
        log.warn("Using STUB FabricGatewayService for commitMerkleRoot root={} txId={}", merkleRoot, txId);
        return new FabricTransactionResult(txId, true, "STUB_COMMITTED");
    }
}
