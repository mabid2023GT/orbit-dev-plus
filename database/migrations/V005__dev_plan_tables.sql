-- Dev plan tables — execution queue and dependency graph

CREATE TABLE dev_plan (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id      UUID NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    status          VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    total_tickets   INTEGER,
    confirmed_at    TIMESTAMP,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_dev_plan_project UNIQUE (project_id)
);

CREATE TABLE ticket_order (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dev_plan_id     UUID NOT NULL REFERENCES dev_plan(id) ON DELETE CASCADE,
    ticket_id       UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    position        INTEGER NOT NULL,
    rationale       TEXT,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_ticket_order_position UNIQUE (dev_plan_id, position)
);

CREATE INDEX idx_ticket_order_dev_plan ON ticket_order(dev_plan_id);

CREATE TABLE dependency_edge (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dev_plan_id     UUID NOT NULL REFERENCES dev_plan(id) ON DELETE CASCADE,
    from_ticket_id  UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    to_ticket_id    UUID NOT NULL REFERENCES ticket(id) ON DELETE CASCADE,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_dependency_edge UNIQUE (dev_plan_id, from_ticket_id, to_ticket_id)
);

CREATE INDEX idx_dependency_edge_dev_plan ON dependency_edge(dev_plan_id);
