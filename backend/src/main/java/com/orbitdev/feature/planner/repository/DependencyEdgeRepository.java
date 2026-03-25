package com.orbitdev.feature.planner.repository;

import com.orbitdev.feature.planner.model.DependencyEdge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DependencyEdgeRepository extends JpaRepository<DependencyEdge, UUID> {

    List<DependencyEdge> findByDevPlanId(UUID devPlanId);

    void deleteByDevPlanId(UUID devPlanId);
}
