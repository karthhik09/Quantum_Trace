package com.quantumtrace.evidence.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "evidence_records")
public class EvidenceRecord {

    @Id
    @Column(name = "evidence_id", length = 64, nullable = false)
    private String evidenceId;

    @Column(name = "batch_id", length = 128, nullable = false)
    private String batchId;

    @Column(name = "event_id", length = 128, nullable = false)
    private String eventId;

    @Column(name = "organisation_id", length = 128, nullable = false)
    private String organisationId;

    @Column(name = "evidence_type", length = 64, nullable = false)
    private String evidenceType;

    @Column(name = "idempotency_key", length = 255, nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "event_timestamp", nullable = false)
    private Instant eventTimestamp;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "envelope_version", length = 16, nullable = false)
    private String envelopeVersion;

    @Column(name = "canonicalization_spec", length = 32, nullable = false)
    private String canonicalizationSpec;

    @Column(name = "hash_algorithm", length = 16, nullable = false)
    private String hashAlgorithm;

    @Column(name = "sha256_hash", length = 64, nullable = false)
    private String sha256Hash;

    @Column(name = "payload_size_bytes", nullable = false)
    private long payloadSizeBytes;

    @Column(name = "object_bucket", length = 128, nullable = false)
    private String objectBucket;

    @Column(name = "object_key", length = 512, nullable = false)
    private String objectKey;

    @Column(name = "object_etag", length = 128)
    private String objectEtag;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_status", length = 32, nullable = false)
    private StorageStatus storageStatus;

    protected EvidenceRecord() {
        // Required by JPA
    }

    public EvidenceRecord(
            String evidenceId,
            String batchId,
            String eventId,
            String organisationId,
            String evidenceType,
            String idempotencyKey,
            Instant eventTimestamp,
            Instant createdAt,
            Instant updatedAt,
            String envelopeVersion,
            String canonicalizationSpec,
            String hashAlgorithm,
            String sha256Hash,
            long payloadSizeBytes,
            String objectBucket,
            String objectKey,
            String objectEtag,
            StorageStatus storageStatus
    ) {
        this.evidenceId = evidenceId;
        this.batchId = batchId;
        this.eventId = eventId;
        this.organisationId = organisationId;
        this.evidenceType = evidenceType;
        this.idempotencyKey = idempotencyKey;
        this.eventTimestamp = eventTimestamp;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.envelopeVersion = envelopeVersion;
        this.canonicalizationSpec = canonicalizationSpec;
        this.hashAlgorithm = hashAlgorithm;
        this.sha256Hash = sha256Hash;
        this.payloadSizeBytes = payloadSizeBytes;
        this.objectBucket = objectBucket;
        this.objectKey = objectKey;
        this.objectEtag = objectEtag;
        this.storageStatus = storageStatus;
    }

    public String getEvidenceId() { return evidenceId; }
    public String getBatchId() { return batchId; }
    public String getEventId() { return eventId; }
    public String getOrganisationId() { return organisationId; }
    public String getEvidenceType() { return evidenceType; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getEventTimestamp() { return eventTimestamp; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getEnvelopeVersion() { return envelopeVersion; }
    public String getCanonicalizationSpec() { return canonicalizationSpec; }
    public String getHashAlgorithm() { return hashAlgorithm; }
    public String getSha256Hash() { return sha256Hash; }
    public long getPayloadSizeBytes() { return payloadSizeBytes; }
    public String getObjectBucket() { return objectBucket; }
    public String getObjectKey() { return objectKey; }
    public String getObjectEtag() { return objectEtag; }
    public StorageStatus getStorageStatus() { return storageStatus; }
}
