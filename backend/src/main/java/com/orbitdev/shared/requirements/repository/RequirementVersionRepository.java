package com.orbitdev.shared.requirements.repository;

import com.orbitdev.shared.requirements.model.RequirementVersion;
import com.orbitdev.shared.requirements.model.RequirementVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RequirementVersionRepository extends JpaRepository<RequirementVersion, UUID> {

    List<RequirementVersion> findByProjectIdAndStatus(UUID projectId, RequirementVersionStatus status);

    List<RequirementVersion> findByProjectIdOrderByVersionDesc(UUID projectId);

    Optional<RequirementVersion> findTopByProjectIdAndStatusOrderByVersionDesc(UUID projectId, RequirementVersionStatus status);

    long countByProjectId(UUID projectId);
}
