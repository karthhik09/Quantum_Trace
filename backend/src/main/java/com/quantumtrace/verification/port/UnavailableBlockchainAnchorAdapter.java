package com.quantumtrace.verification.port;

import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;

public class UnavailableBlockchainAnchorAdapter implements BlockchainAnchorReader {

    @Override
    public VerificationStageResult verifyAnchoredRoot(String merkleRoot, String expectedTxId) {
        return new VerificationStageResult(
                VerificationStageStatus.UNAVAILABLE,
                "Hyperledger Fabric anchor reader adapter (Developer 1) is not integrated yet"
        );
    }
}
