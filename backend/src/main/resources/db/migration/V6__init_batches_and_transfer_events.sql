CREATE TABLE batches (
    id BIGSERIAL PRIMARY KEY,
    batch_id VARCHAR(64) NOT NULL UNIQUE,
    medicine_name VARCHAR(255) NOT NULL,
    manufacturer_id VARCHAR(64) NOT NULL,
    quantity INTEGER NOT NULL,
    manufacturing_date DATE NOT NULL,
    expiry_date DATE NOT NULL,
    current_owner VARCHAR(64) NOT NULL,
    pending_receiver VARCHAR(64),
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_batches_manufacturer
        FOREIGN KEY (manufacturer_id) REFERENCES organisations (organisation_id),
    CONSTRAINT fk_batches_current_owner
        FOREIGN KEY (current_owner) REFERENCES organisations (organisation_id)
);

CREATE TABLE transfer_events (
    id BIGSERIAL PRIMARY KEY,
    event_id VARCHAR(64) NOT NULL UNIQUE,
    batch_id VARCHAR(64) NOT NULL,
    from_organisation VARCHAR(64) NOT NULL,
    to_organisation VARCHAR(64) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    quantity INTEGER NOT NULL,
    event_timestamp TIMESTAMP WITH TIME ZONE NOT NULL,
    key_id VARCHAR(128) NOT NULL,
    signing_algorithm VARCHAR(64) NOT NULL,
    evidence_id VARCHAR(128),
    evidence_hash VARCHAR(128),
    transaction_id VARCHAR(128),
    transaction_status VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(128) UNIQUE,
    CONSTRAINT fk_transfer_events_batch
        FOREIGN KEY (batch_id) REFERENCES batches (batch_id)
);

CREATE INDEX idx_batches_owner ON batches (current_owner);
CREATE INDEX idx_batches_status ON batches (status);
CREATE INDEX idx_transfer_events_batch_time ON transfer_events (batch_id, event_timestamp);

