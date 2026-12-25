package com.quantumtrace.backend.transfer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmReceiptRequest(
        @NotBlank(message = "receiverOrganisation is required")
        @Size(max = 64)
        String receiverOrganisation,

        @Size(max = 128)
        String idempotencyKey
) {
}

