package com.quantumtrace.backend.batch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

// Supporting metadata for a medicine batch. Hyperledger Fabric is the authoritative ledger.
@Entity
@Table(name = "batches")
@Getter
@Setter
@NoArgsConstructor
public class BatchMetadata {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_id", nullable = false, unique = true, length = 64)
    private String batchId;

    @Column(name = "medicine_name", nullable = false)
    private String medicineName;

    @Column(name = "manufacturer_id", nullable = false, length = 64)
    private String manufacturerId;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "manufacturing_date", nullable = false)
    private LocalDate manufacturingDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "current_owner", nullable = false, length = 64)
    private String currentOwner;

    @Column(name = "pending_receiver", length = 64)
    private String pendingReceiver;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private BatchStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.status == null) {
            this.status = BatchStatus.CREATED;
        }
    }
}

