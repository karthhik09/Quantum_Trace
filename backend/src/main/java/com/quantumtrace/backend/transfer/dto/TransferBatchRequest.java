package com.quantumtrace.backend.transfer.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TransferBatchRequest(
        @NotBlank(message = "fromOrganisation is required")
        @Size(max = 64)
        String fromOrganisation,

        @NotBlank(message = "toOrganisation is required")
        @Size(max = 64)
        String toOrganisation,

        @Min(value = 1, message = "quantity must be at least 1")
        int quantity,

        @Size(max = 128)
        String idempotencyKey
) {
}

