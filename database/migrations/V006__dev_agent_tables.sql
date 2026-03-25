-- Dev agent tables — agent runs and pipeline results

CREATE TABLE agent_run (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id           UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    agent_type          VARCHAR(50) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'RUNNING',
    pipeline_loop       INTEGER NOT NULL DEFAULT 1,
    agent_attempt       INTEGER NOT NULL DEFAULT 1,
    input_tokens        INTEGER DEFAULT 0,
    output_tokens       INTEGER DEFAULT 0,
    total_tokens        INTEGER DEFAULT 0,
    output_data         JSONB,
    error_message       TEXT,
    started_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMP
);

CREATE INDEX idx_agent_run_ticket ON agent_run(ticket_id);
CREATE INDEX idx_agent_run_agent_type ON agent_run(agent_type);

CREATE TABLE pipeline_result (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id           UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    status              VARCHAR(20) NOT NULL,
    pipeline_loop       INTEGER NOT NULL,
    failed_at_agent     VARCHAR(50),
    failure_type        VARCHAR(50),
    failure_summary     TEXT,
    failure_details     TEXT,
    agent_suggestion    TEXT,
    pr_url              VARCHAR(500),
    pr_number           INTEGER,
    branch_name         VARCHAR(255),
    commit_message      TEXT,
    total_input_tokens  INTEGER DEFAULT 0,
    total_output_tokens INTEGER DEFAULT 0,
    total_tokens        INTEGER DEFAULT 0,
    started_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMP
);

CREATE INDEX idx_pipeline_result_ticket ON pipeline_result(ticket_id);
