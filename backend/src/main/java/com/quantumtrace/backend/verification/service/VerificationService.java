package com.quantumtrace.backend.verification.service;

import com.quantumtrace.backend.verification.dto.VerificationResult;

// Integration interface for Developer 2's verification module.
public interface VerificationService {
    VerificationResult verifyEvent(String eventId);
}

