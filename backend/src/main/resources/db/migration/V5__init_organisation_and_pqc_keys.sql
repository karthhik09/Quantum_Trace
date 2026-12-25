CREATE TABLE organisations (
    id BIGSERIAL PRIMARY KEY,
    organisation_id VARCHAR(64) NOT NULL UNIQUE,
    organisation_name VARCHAR(255) NOT NULL,
    organisation_type VARCHAR(32) NOT NULL,
    fabric_msp_id VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE pqc_keys (
    id BIGSERIAL PRIMARY KEY,
    key_id VARCHAR(128) NOT NULL UNIQUE,
    organisation_id VARCHAR(64) NOT NULL,
    algorithm VARCHAR(64) NOT NULL,
    public_key_reference VARCHAR(512) NOT NULL,
    public_key_hash VARCHAR(128) NOT NULL,
    key_version INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_pqc_keys_organisation
        FOREIGN KEY (organisation_id) REFERENCES organisations (organisation_id)
);

CREATE INDEX idx_organisations_type ON organisations (organisation_type);
CREATE INDEX idx_pqc_keys_org_status ON pqc_keys (organisation_id, status);

