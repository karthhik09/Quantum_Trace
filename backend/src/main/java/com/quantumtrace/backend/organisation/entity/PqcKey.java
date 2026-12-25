package com.quantumtrace.backend.organisation.entity;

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

// Metadata for an organisation's PQC public key. Private keys are never stored here.
@Entity
@Table(name = "pqc_keys")
@Getter
@Setter
@NoArgsConstructor
public class PqcKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "key_id", nullable = false, unique = true, length = 128)
    private String keyId;

    @Column(name = "organisation_id", nullable = false, length = 64)
    private String organisationId;

    @Column(name = "algorithm", nullable = false, length = 64)
    private String algorithm;

    @Column(name = "public_key_reference", nullable = false, length = 512)
    private String publicKeyReference;

    @Column(name = "public_key_hash", nullable = false, length = 128)
    private String publicKeyHash;

    @Column(name = "key_version", nullable = false)
    private Integer keyVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PqcKeyStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.status == null) {
            this.status = PqcKeyStatus.ACTIVE;
        }
    }
}

