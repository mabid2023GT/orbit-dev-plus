-- Review session table — tracks human review iterations per phase

CREATE TABLE review_session (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id      UUID NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    phase           VARCHAR(50) NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING_REVIEW',
    iteration       INTEGER NOT NULL DEFAULT 1,
    agent_output    JSONB NOT NULL,
    user_feedback   TEXT,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_review_session_project ON review_session(project_id);
CREATE INDEX idx_review_session_phase ON review_session(phase);
