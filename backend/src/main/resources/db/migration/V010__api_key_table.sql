-- API key table — encrypted BYOK keys for Claude API access

CREATE TABLE api_key (
    id                BIGSERIAL PRIMARY KEY,
    provider          VARCHAR(50) NOT NULL DEFAULT 'CLAUDE',
    key_encrypted     BYTEA NOT NULL,
    key_hint          VARCHAR(20) NOT NULL,
    status            VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    first_used_at     TIMESTAMP,
    connected_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    disconnected_at   TIMESTAMP,
    created_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_api_key_status ON api_key(status);
