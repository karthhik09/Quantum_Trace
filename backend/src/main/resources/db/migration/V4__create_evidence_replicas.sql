CREATE TABLE evidence_replicas (
    id                VARCHAR(64)  NOT NULL,
    evidence_id       VARCHAR(64)  NOT NULL,
    storage_node      VARCHAR(64)  NOT NULL,
    bucket_name       VARCHAR(128) NOT NULL,
    object_key        VARCHAR(512) NOT NULL,
    sha256_hash       VARCHAR(64)  NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    status            VARCHAR(32)  NOT NULL,
    last_verified_at  TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_evidence_replicas PRIMARY KEY (id),
    CONSTRAINT fk_evidence_replicas_evidence FOREIGN KEY (evidence_id)
        REFERENCES evidence_records (evidence_id) ON DELETE CASCADE,
    CONSTRAINT uk_evidence_replica_node UNIQUE (evidence_id, storage_node),
    CONSTRAINT chk_replica_sha256_length CHECK (char_length(sha256_hash) = 64),
    CONSTRAINT chk_replica_size_bytes CHECK (size_bytes >= 0)
);

CREATE INDEX idx_evidence_replicas_evidence_id ON evidence_replicas (evidence_id);
CREATE INDEX idx_evidence_replicas_status ON evidence_replicas (status);
CREATE INDEX idx_evidence_replicas_node ON evidence_replicas (storage_node);
