package com.orbitdev.feature.sprint.repository;

import com.orbitdev.feature.sprint.model.Epic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface EpicRepository extends JpaRepository<Epic, UUID> {

    List<Epic> findBySprintPlanIdOrderByDisplayOrderAsc(UUID sprintPlanId);
}
