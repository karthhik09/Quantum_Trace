package com.quantumtrace.evidence.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Non-secret signature metadata attached to a signed supply-chain event.
 * Private keys must never be sent to or stored in the evidence module.
 */
public record SignatureMetadata(
        @NotBlank(message = "Signature algorithm must not be blank")
        @Size(max = 64)
        String algorithm,

        @NotBlank(message = "Signer organisation ID must not be blank")
        @Size(max = 128)
        String signerOrgId,

        @Size(max = 256)
        String publicKeyRef,

        @NotBlank(message = "Signature value must not be blank")
        @Size(max = 16384)
        String signatureBase64
) {
}
