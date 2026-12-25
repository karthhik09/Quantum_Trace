package com.quantumtrace.blockchain.service;

import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.UUID;

// Temporary stub until Hyperledger Fabric Gateway Java client is integrated.
// Registered via IntegrationStubsConfig to avoid @ConditionalOnMissingBean ordering issues.
@Slf4j
public class StubFabricGatewayService implements FabricGatewayService {

    @Override
    public FabricTransactionResult createBatch(
            String batchId, String medicineName, String manufacturerId, int quantity,
            LocalDate manufacturingDate, LocalDate expiryDate, String eventId,
            String evidenceId, String evidenceHash
    ) {
        String txId = "STUB-TX-" + UUID.randomUUID().toString().substring(0, 8);
        log.warn("Using STUB FabricGatewayService for createBatch batchId={} txId={}", batchId, txId);
        return new FabricTransactionResult(txId, true, "STUB_COMMITTED");
    }

    @Override
    public FabricTransactionResult transferBatch(
            String batchId, String eventId, String fromOrg, String toOrg,
            int quantity, String evidenceId, String evidenceHash
    ) {
        String txId = "STUB-TX-" + UUID.randomUUID().toString().substring(0, 8);
        log.warn("Using STUB FabricGatewayService for transferBatch batchId={} txId={}", batchId, txId);
        return new FabricTransactionResult(txId, true, "STUB_COMMITTED");
    }

    @Override
    public FabricTransactionResult confirmReceipt(
            String batchId, String eventId, String receiverOrg,
            String evidenceId, String evidenceHash
    ) {
        String txId = "STUB-TX-" + UUID.randomUUID().toString().substring(0, 8);
        log.warn("Using STUB FabricGatewayService for confirmReceipt batchId={} txId={}", batchId, txId);
        return new FabricTransactionResult(txId, true, "STUB_COMMITTED");
    }
}
