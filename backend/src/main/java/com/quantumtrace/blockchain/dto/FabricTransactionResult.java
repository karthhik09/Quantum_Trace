package com.quantumtrace.blockchain.dto;

public record FabricTransactionResult(
        String transactionId,
        boolean committed,
        String statusMessage
) {
}

