package com.quantumtrace.backend.organisation.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Registers public-key metadata only. Private keys must never be sent to this API.
public record RegisterPqcKeyRequest(
        @NotBlank(message = "keyId is required")
        @Size(max = 128, message = "keyId must be at most 128 characters")
        String keyId,

        @NotBlank(message = "algorithm is required")
        @Size(max = 64, message = "algorithm must be at most 64 characters")
        String algorithm,

        @NotBlank(message = "publicKeyReference is required")
        @Size(max = 512, message = "publicKeyReference must be at most 512 characters")
        String publicKeyReference,

        @NotBlank(message = "publicKeyHash is required")
        @Size(max = 128, message = "publicKeyHash must be at most 128 characters")
        String publicKeyHash,

        @Min(value = 1, message = "keyVersion must be at least 1")
        int keyVersion
) {
}

