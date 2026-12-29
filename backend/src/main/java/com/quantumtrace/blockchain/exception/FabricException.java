package com.quantumtrace.blockchain.exception;

// Thrown when a Hyperledger Fabric submission or query fails.
public class FabricException extends RuntimeException {
    public FabricException(String message) {
        super(message);
    }
}

