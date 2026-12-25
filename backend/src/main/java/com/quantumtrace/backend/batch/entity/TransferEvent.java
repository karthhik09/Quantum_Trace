package com.quantumtrace.backend.batch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

// Supporting metadata linking a supply-chain event to off-chain evidence and a Fabric transaction.
@Entity
@Table(name = "transfer_events")
@Getter
@Setter
@NoArgsConstructor
public class TransferEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "batch_id", nullable = false, length = 64)
    private String batchId;

    @Column(name = "from_organisation", nullable = false, length = 64)
    private String fromOrganisation;

    @Column(name = "to_organisation", nullable = false, length = 64)
    private String toOrganisation;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 32)
    private TransferEventType eventType;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "event_timestamp", nullable = false)
    private Instant eventTimestamp;

    @Column(name = "key_id", nullable = false, length = 128)
    private String keyId;

    @Column(name = "signing_algorithm", nullable = false, length = 64)
    private String signingAlgorithm;

    @Column(name = "evidence_id", length = 128)
    private String evidenceId;

    @Column(name = "evidence_hash", length = 128)
    private String evidenceHash;

    @Column(name = "transaction_id", length = 128)
    private String transactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_status", nullable = false, length = 32)
    private TransactionStatus transactionStatus;

    @Column(name = "idempotency_key", unique = true, length = 128)
    private String idempotencyKey;
}

