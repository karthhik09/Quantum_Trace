CREATE TABLE merkle_commitments (
    id                VARCHAR(64)  NOT NULL,
    merkle_root       VARCHAR(64)  NOT NULL,
    hash_algorithm    VARCHAR(16)  NOT NULL,
    tree_scheme       VARCHAR(32)  NOT NULL,
    leaf_count        INT          NOT NULL,
    status            VARCHAR(32)  NOT NULL,
    blockchain_tx_id  VARCHAR(128),
    committed_at      TIMESTAMPTZ  NOT NULL,
    anchored_at       TIMESTAMPTZ,

    CONSTRAINT pk_merkle_commitments PRIMARY KEY (id),
    CONSTRAINT uk_merkle_commitments_root UNIQUE (merkle_root),
    CONSTRAINT chk_merkle_root_length CHECK (char_length(merkle_root) = 64),
    CONSTRAINT chk_merkle_leaf_count CHECK (leaf_count > 0)
);

CREATE TABLE merkle_leaves (
    id               VARCHAR(64) NOT NULL,
    commitment_id    VARCHAR(64) NOT NULL,
    evidence_id      VARCHAR(64) NOT NULL,
    leaf_index       INT         NOT NULL,
    evidence_sha256  VARCHAR(64) NOT NULL,
    leaf_hash        VARCHAR(64) NOT NULL,

    CONSTRAINT pk_merkle_leaves PRIMARY KEY (id),
    CONSTRAINT fk_merkle_leaves_commitment FOREIGN KEY (commitment_id)
        REFERENCES merkle_commitments (id) ON DELETE CASCADE,
    CONSTRAINT fk_merkle_leaves_evidence FOREIGN KEY (evidence_id)
        REFERENCES evidence_records (evidence_id),
    CONSTRAINT uk_merkle_leaf_evidence UNIQUE (evidence_id),
    CONSTRAINT uk_merkle_leaf_index UNIQUE (commitment_id, leaf_index),
    CONSTRAINT chk_merkle_leaf_index CHECK (leaf_index >= 0),
    CONSTRAINT chk_merkle_leaf_evidence_sha_len CHECK (char_length(evidence_sha256) = 64),
    CONSTRAINT chk_merkle_leaf_hash_len CHECK (char_length(leaf_hash) = 64)
);

CREATE INDEX idx_merkle_commitments_status ON merkle_commitments (status);
CREATE INDEX idx_merkle_commitments_committed_at ON merkle_commitments (committed_at);
CREATE INDEX idx_merkle_leaves_commitment_id ON merkle_leaves (commitment_id);
CREATE INDEX idx_merkle_leaves_evidence_id ON merkle_leaves (evidence_id);
