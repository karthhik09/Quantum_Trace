package com.quantumtrace.backend.blockchain.dto;

public record FabricTransactionResult(
        String transactionId,
        boolean committed,
        String statusMessage
) {
}

