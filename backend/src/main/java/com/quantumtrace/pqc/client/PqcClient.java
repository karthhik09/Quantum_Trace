package com.quantumtrace.pqc.client;

import com.quantumtrace.pqc.dto.PqcSignRequest;
import com.quantumtrace.pqc.dto.PqcSignResponse;
import com.quantumtrace.pqc.dto.PqcVerifyRequest;
import com.quantumtrace.pqc.dto.PqcVerifyResponse;

// Boundary for the isolated Python FastAPI ML-DSA-65 service.
public interface PqcClient {
    PqcSignResponse sign(PqcSignRequest request);
    PqcVerifyResponse verify(PqcVerifyRequest request);
}

