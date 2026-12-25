package com.quantumtrace.backend.batch.dto;

import com.quantumtrace.backend.batch.entity.BatchMetadata;
import com.quantumtrace.backend.batch.entity.BatchStatus;

import java.time.Instant;
import java.time.LocalDate;

public record BatchResponse(
        String batchId,
        String medicineName,
        String manufacturerId,
        Integer quantity,
        LocalDate manufacturingDate,
        LocalDate expiryDate,
        String currentOwner,
        String pendingReceiver,
        BatchStatus status,
        Instant createdAt
) {
    public static BatchResponse from(BatchMetadata batch) {
        return new BatchResponse(
                batch.getBatchId(),
                batch.getMedicineName(),
                batch.getManufacturerId(),
                batch.getQuantity(),
                batch.getManufacturingDate(),
                batch.getExpiryDate(),
                batch.getCurrentOwner(),
                batch.getPendingReceiver(),
                batch.getStatus(),
                batch.getCreatedAt()
        );
    }
}

