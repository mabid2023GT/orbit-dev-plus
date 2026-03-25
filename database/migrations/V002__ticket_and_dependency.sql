-- Ticket and ticket dependency tables

CREATE TABLE ticket (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id          UUID NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    display_id          VARCHAR(20) NOT NULL,
    title               VARCHAR(500) NOT NULL,
    description         TEXT,
    type                VARCHAR(20) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    story_points        INTEGER,
    parent_display_id   VARCHAR(20),
    queue_position      INTEGER,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_ticket_display_id_project UNIQUE (project_id, display_id)
);

CREATE INDEX idx_ticket_project_id ON ticket(project_id);
CREATE INDEX idx_ticket_status ON ticket(status);
CREATE INDEX idx_ticket_display_id ON ticket(display_id);

CREATE TABLE ticket_dependency (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id           UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    depends_on_id       UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_ticket_dependency UNIQUE (ticket_id, depends_on_id),
    CONSTRAINT chk_no_self_dependency CHECK (ticket_id != depends_on_id)
);

CREATE INDEX idx_ticket_dependency_ticket ON ticket_dependency(ticket_id);
CREATE INDEX idx_ticket_dependency_depends_on ON ticket_dependency(depends_on_id);
