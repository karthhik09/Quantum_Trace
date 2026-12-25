package com.quantumtrace.backend.blockchain.service;

import com.quantumtrace.backend.blockchain.dto.FabricTransactionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

// Temporary stub until Hyperledger Fabric Gateway Java client is integrated (Milestone 4).
@Slf4j
@Component
@ConditionalOnProperty(name = "quantumtrace.stubs.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnMissingBean(name = "realFabricGatewayService")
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

