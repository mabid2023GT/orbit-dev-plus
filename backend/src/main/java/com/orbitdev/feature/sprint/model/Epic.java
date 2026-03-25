package com.orbitdev.feature.sprint.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "epic")
public class Epic {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "sprint_plan_id", nullable = false)
    private UUID sprintPlanId;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "enrichment_status", length = 20)
    private String enrichmentStatus = "PENDING";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSprintPlanId() { return sprintPlanId; }
    public void setSprintPlanId(UUID sprintPlanId) { this.sprintPlanId = sprintPlanId; }
    public UUID getTicketId() { return ticketId; }
    public void setTicketId(UUID ticketId) { this.ticketId = ticketId; }
    public int getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(int displayOrder) { this.displayOrder = displayOrder; }
    public String getEnrichmentStatus() { return enrichmentStatus; }
    public void setEnrichmentStatus(String enrichmentStatus) { this.enrichmentStatus = enrichmentStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
