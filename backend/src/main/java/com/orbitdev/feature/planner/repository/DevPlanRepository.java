package com.orbitdev.feature.planner.repository;

import com.orbitdev.feature.planner.model.DevPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface DevPlanRepository extends JpaRepository<DevPlan, UUID> {

    Optional<DevPlan> findByProjectId(UUID projectId);
}
