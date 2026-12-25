CREATE TABLE evidence_records (
    evidence_id           VARCHAR(64)  NOT NULL,
    batch_id              VARCHAR(128) NOT NULL,
    event_id              VARCHAR(128) NOT NULL,
    organisation_id       VARCHAR(128) NOT NULL,
    evidence_type         VARCHAR(64)  NOT NULL,
    idempotency_key       VARCHAR(255) NOT NULL,
    event_timestamp       TIMESTAMPTZ  NOT NULL,
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    envelope_version      VARCHAR(16)  NOT NULL,
    canonicalization_spec VARCHAR(32)  NOT NULL,
    hash_algorithm        VARCHAR(16)  NOT NULL,
    sha256_hash           VARCHAR(64)  NOT NULL,
    payload_size_bytes    BIGINT       NOT NULL,
    object_bucket         VARCHAR(128) NOT NULL,
    object_key            VARCHAR(512) NOT NULL,
    object_etag           VARCHAR(128),
    storage_status        VARCHAR(32)  NOT NULL,

    CONSTRAINT pk_evidence_records PRIMARY KEY (evidence_id),
    CONSTRAINT uk_evidence_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT uk_evidence_event_type UNIQUE (event_id, evidence_type),
    CONSTRAINT uk_evidence_object_ref UNIQUE (object_bucket, object_key),
    CONSTRAINT chk_evidence_sha256_length CHECK (char_length(sha256_hash) = 64),
    CONSTRAINT chk_evidence_payload_size CHECK (payload_size_bytes >= 0)
);

CREATE INDEX idx_evidence_batch_id ON evidence_records (batch_id);
CREATE INDEX idx_evidence_event_id ON evidence_records (event_id);
CREATE INDEX idx_evidence_organisation_id ON evidence_records (organisation_id);
CREATE INDEX idx_evidence_sha256_hash ON evidence_records (sha256_hash);
CREATE INDEX idx_evidence_storage_status ON evidence_records (storage_status);
CREATE INDEX idx_evidence_created_at ON evidence_records (created_at);
