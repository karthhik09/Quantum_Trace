package com.quantumtrace.storage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "evidence_replicas")
public class EvidenceReplica {

    @Id
    @Column(name = "id", length = 64, nullable = false)
    private String id;

    @Column(name = "evidence_id", length = 64, nullable = false)
    private String evidenceId;

    @Column(name = "storage_node", length = 64, nullable = false)
    private String storageNode;

    @Column(name = "bucket_name", length = 128, nullable = false)
    private String bucketName;

    @Column(name = "object_key", length = 512, nullable = false)
    private String objectKey;

    @Column(name = "sha256_hash", length = 64, nullable = false)
    private String sha256Hash;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private ReplicaStatus status;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected EvidenceReplica() {
        // Required by JPA
    }

    public EvidenceReplica(
            String id,
            String evidenceId,
            String storageNode,
            String bucketName,
            String objectKey,
            String sha256Hash,
            long sizeBytes,
            ReplicaStatus status,
            Instant lastVerifiedAt,
            Instant createdAt
    ) {
        this.id = id;
        this.evidenceId = evidenceId;
        this.storageNode = storageNode;
        this.bucketName = bucketName;
        this.objectKey = objectKey;
        this.sha256Hash = sha256Hash;
        this.sizeBytes = sizeBytes;
        this.status = status;
        this.lastVerifiedAt = lastVerifiedAt;
        this.createdAt = createdAt;
    }

    public void updateVerification(ReplicaStatus status, Instant verifiedAt) {
        this.status = status;
        this.lastVerifiedAt = verifiedAt;
    }

    public String getId() { return id; }
    public String getEvidenceId() { return evidenceId; }
    public String getStorageNode() { return storageNode; }
    public String getBucketName() { return bucketName; }
    public String getObjectKey() { return objectKey; }
    public String getSha256Hash() { return sha256Hash; }
    public long getSizeBytes() { return sizeBytes; }
    public ReplicaStatus getStatus() { return status; }
    public Instant getLastVerifiedAt() { return lastVerifiedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
