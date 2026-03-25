-- Sprint plan tables — hierarchical backlog structure

CREATE TABLE sprint_plan (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id      UUID NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    total_story_points INTEGER,
    total_tickets   INTEGER,
    confirmed_at    TIMESTAMP,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_sprint_plan_project UNIQUE (project_id)
);

CREATE TABLE epic (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sprint_plan_id  UUID NOT NULL REFERENCES sprint_plan(id) ON DELETE CASCADE,
    ticket_id       UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    display_order   INTEGER NOT NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE story (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    epic_id         UUID NOT NULL REFERENCES epic(id) ON DELETE CASCADE,
    ticket_id       UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    display_order   INTEGER NOT NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE task (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    story_id        UUID NOT NULL REFERENCES story(id) ON DELETE CASCADE,
    ticket_id       UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    display_order   INTEGER NOT NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
