package com.quantumtrace.verification.port;

import com.quantumtrace.verification.api.dto.VerificationStageResult;

/**
 * Outbound port for Developer 1's Hyperledger Fabric anchor lookup adapter.
 * Default implementation reports UNAVAILABLE until Fabric Gateway integration is wired in.
 */
public interface BlockchainAnchorReader {

    VerificationStageResult verifyAnchoredRoot(String merkleRoot, String expectedTxId);
}
