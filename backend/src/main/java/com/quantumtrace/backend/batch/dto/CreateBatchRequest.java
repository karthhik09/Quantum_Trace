package com.quantumtrace.backend.batch.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateBatchRequest(
        @NotBlank(message = "batchId is required")
        @Size(max = 64, message = "batchId must be at most 64 characters")
        String batchId,

        @NotBlank(message = "medicineName is required")
        @Size(max = 255, message = "medicineName must be at most 255 characters")
        String medicineName,

        @NotBlank(message = "manufacturerId is required")
        @Size(max = 64, message = "manufacturerId must be at most 64 characters")
        String manufacturerId,

        @Min(value = 1, message = "quantity must be at least 1")
        int quantity,

        @NotNull(message = "manufacturingDate is required")
        LocalDate manufacturingDate,

        @NotNull(message = "expiryDate is required")
        LocalDate expiryDate
) {
}

