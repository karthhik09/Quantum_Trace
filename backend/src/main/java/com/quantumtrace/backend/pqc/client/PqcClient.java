package com.quantumtrace.backend.pqc.client;

import com.quantumtrace.backend.pqc.dto.PqcSignRequest;
import com.quantumtrace.backend.pqc.dto.PqcSignResponse;
import com.quantumtrace.backend.pqc.dto.PqcVerifyRequest;
import com.quantumtrace.backend.pqc.dto.PqcVerifyResponse;

// Boundary for the isolated Python FastAPI ML-DSA-65 service.
public interface PqcClient {
    PqcSignResponse sign(PqcSignRequest request);
    PqcVerifyResponse verify(PqcVerifyRequest request);
}

