package com.orbitdev.shared.requirements.repository;

import com.orbitdev.shared.requirements.model.ProjectRequirement;
import com.orbitdev.shared.requirements.model.RequirementCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProjectRequirementRepository extends JpaRepository<ProjectRequirement, UUID> {

    List<ProjectRequirement> findByVersionIdOrderByDisplayOrder(UUID versionId);

    long countByVersionId(UUID versionId);

    List<ProjectRequirement> findByVersionIdAndCategory(UUID versionId, RequirementCategory category);
}
