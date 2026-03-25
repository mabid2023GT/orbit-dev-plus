package com.orbitdev.shared.ticket.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket_dependency")
public class TicketDependency {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "depends_on_id", nullable = false)
    private UUID dependsOnId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getTicketId() { return ticketId; }
    public void setTicketId(UUID ticketId) { this.ticketId = ticketId; }

    public UUID getDependsOnId() { return dependsOnId; }
    public void setDependsOnId(UUID dependsOnId) { this.dependsOnId = dependsOnId; }

    public Instant getCreatedAt() { return createdAt; }
}
