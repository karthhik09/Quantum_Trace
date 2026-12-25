package com.quantumtrace.verification.service;

import com.quantumtrace.verification.api.dto.VerificationReportResponse;

public interface EvidenceVerificationService {

    VerificationReportResponse verifyEvidence(String evidenceId);
}
