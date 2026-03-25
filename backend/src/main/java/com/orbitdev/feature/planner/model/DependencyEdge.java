package com.orbitdev.feature.planner.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dependency_edge")
public class DependencyEdge {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "dev_plan_id", nullable = false)
    private UUID devPlanId;

    @Column(name = "from_ticket_id", nullable = false)
    private UUID fromTicketId;

    @Column(name = "to_ticket_id", nullable = false)
    private UUID toTicketId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getDevPlanId() { return devPlanId; }
    public void setDevPlanId(UUID devPlanId) { this.devPlanId = devPlanId; }
    public UUID getFromTicketId() { return fromTicketId; }
    public void setFromTicketId(UUID fromTicketId) { this.fromTicketId = fromTicketId; }
    public UUID getToTicketId() { return toTicketId; }
    public void setToTicketId(UUID toTicketId) { this.toTicketId = toTicketId; }
    public Instant getCreatedAt() { return createdAt; }
}
