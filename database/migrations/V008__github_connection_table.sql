-- GitHub connection table — per-project repo access credentials

CREATE TABLE github_connection (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id      UUID NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    repo_url        VARCHAR(500) NOT NULL,
    encrypted_pat   TEXT NOT NULL,
    base_branch     VARCHAR(255) NOT NULL DEFAULT 'main',
    validated       BOOLEAN NOT NULL DEFAULT FALSE,
    validated_at    TIMESTAMP,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_github_connection_project UNIQUE (project_id)
);
