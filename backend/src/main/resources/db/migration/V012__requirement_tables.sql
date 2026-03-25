-- V012: Requirement extraction tables + cache token tracking
-- Supports: structured requirements with immutable versioning,
-- sprint plan linkage, and prompt cache usage tracking on agent_run.

-- Requirement version — immutable snapshots
CREATE TABLE project_requirement_version (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id          UUID NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    version             INTEGER NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    total_requirements  INTEGER DEFAULT 0,
    change_summary      TEXT,
    change_magnitude    VARCHAR(20),
    parent_version_id   UUID REFERENCES project_requirement_version(id),
    confirmed_at        TIMESTAMP,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_requirement_version UNIQUE (project_id, version)
);
CREATE INDEX idx_req_version_project ON project_requirement_version(project_id);
CREATE INDEX idx_req_version_status ON project_requirement_version(status);

-- Individual requirements within a version
CREATE TABLE project_requirement (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    version_id          UUID NOT NULL REFERENCES project_requirement_version(id) ON DELETE CASCADE,
    category            VARCHAR(50) NOT NULL,
    title               VARCHAR(500) NOT NULL,
    description         TEXT NOT NULL,
    priority            VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    source_file_id      UUID REFERENCES project_file(id) ON DELETE SET NULL,
    source_reference    VARCHAR(255),
    display_order       INTEGER NOT NULL,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_req_version_id ON project_requirement(version_id);
CREATE INDEX idx_req_category ON project_requirement(category);

-- Track which requirement version each sprint plan was built from
ALTER TABLE sprint_plan ADD COLUMN requirement_version_id UUID REFERENCES project_requirement_version(id);
ALTER TABLE sprint_plan ADD COLUMN outdated BOOLEAN NOT NULL DEFAULT FALSE;

-- Track cache token usage on agent runs
ALTER TABLE agent_run ADD COLUMN cache_creation_tokens INTEGER DEFAULT 0;
ALTER TABLE agent_run ADD COLUMN cache_read_tokens INTEGER DEFAULT 0;
