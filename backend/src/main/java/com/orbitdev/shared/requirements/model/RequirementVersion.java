package com.orbitdev.shared.requirements.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "project_requirement_version")
public class RequirementVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(nullable = false)
    private int version;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private RequirementVersionStatus status = RequirementVersionStatus.DRAFT;

    @Column(name = "total_requirements")
    private int totalRequirements;

    @Column(name = "change_summary", columnDefinition = "TEXT")
    private String changeSummary;

    @Column(name = "change_magnitude", length = 20)
    @Enumerated(EnumType.STRING)
    private ChangeMagnitude changeMagnitude;

    @Column(name = "parent_version_id")
    private UUID parentVersionId;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) { this.projectId = projectId; }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public RequirementVersionStatus getStatus() { return status; }
    public void setStatus(RequirementVersionStatus status) { this.status = status; }

    public int getTotalRequirements() { return totalRequirements; }
    public void setTotalRequirements(int totalRequirements) { this.totalRequirements = totalRequirements; }

    public String getChangeSummary() { return changeSummary; }
    public void setChangeSummary(String changeSummary) { this.changeSummary = changeSummary; }

    public ChangeMagnitude getChangeMagnitude() { return changeMagnitude; }
    public void setChangeMagnitude(ChangeMagnitude changeMagnitude) { this.changeMagnitude = changeMagnitude; }

    public UUID getParentVersionId() { return parentVersionId; }
    public void setParentVersionId(UUID parentVersionId) { this.parentVersionId = parentVersionId; }

    public Instant getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(Instant confirmedAt) { this.confirmedAt = confirmedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
