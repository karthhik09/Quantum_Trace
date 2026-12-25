package com.quantumtrace.backend.batch.dto;

import com.quantumtrace.backend.batch.entity.TransactionStatus;
import com.quantumtrace.backend.batch.entity.TransferEvent;
import com.quantumtrace.backend.batch.entity.TransferEventType;

import java.time.Instant;

public record TransferEventResponse(
        String eventId,
        String batchId,
        String fromOrganisation,
        String toOrganisation,
        TransferEventType eventType,
        Integer quantity,
        Instant eventTimestamp,
        String keyId,
        String signingAlgorithm,
        String evidenceId,
        String evidenceHash,
        String transactionId,
        TransactionStatus transactionStatus
) {
    public static TransferEventResponse from(TransferEvent event) {
        return new TransferEventResponse(
                event.getEventId(),
                event.getBatchId(),
                event.getFromOrganisation(),
                event.getToOrganisation(),
                event.getEventType(),
                event.getQuantity(),
                event.getEventTimestamp(),
                event.getKeyId(),
                event.getSigningAlgorithm(),
                event.getEvidenceId(),
                event.getEvidenceHash(),
                event.getTransactionId(),
                event.getTransactionStatus()
        );
    }
}

