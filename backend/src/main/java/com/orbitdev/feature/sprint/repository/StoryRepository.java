package com.orbitdev.feature.sprint.repository;

import com.orbitdev.feature.sprint.model.Story;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface StoryRepository extends JpaRepository<Story, UUID> {

    List<Story> findByEpicIdOrderByDisplayOrderAsc(UUID epicId);
}
