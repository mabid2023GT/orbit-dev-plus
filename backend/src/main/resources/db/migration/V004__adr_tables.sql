-- Architecture Decision Record tables

CREATE TABLE adr (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id      UUID NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    title           VARCHAR(500) NOT NULL,
    context         TEXT NOT NULL,
    recommendation  VARCHAR(255),
    reasoning       TEXT,
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    display_order   INTEGER NOT NULL,
    confirmed_at    TIMESTAMP,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_adr_project_id ON adr(project_id);

CREATE TABLE adr_option (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    adr_id          UUID NOT NULL REFERENCES adr(id) ON DELETE CASCADE,
    name            VARCHAR(255) NOT NULL,
    pros            TEXT[],
    cons            TEXT[],
    recommended     BOOLEAN NOT NULL DEFAULT FALSE,
    display_order   INTEGER NOT NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_adr_option_adr_id ON adr_option(adr_id);
