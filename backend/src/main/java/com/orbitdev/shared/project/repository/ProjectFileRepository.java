package com.orbitdev.shared.project.repository;

import com.orbitdev.shared.project.model.ProjectFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ProjectFileRepository extends JpaRepository<ProjectFile, UUID> {

    List<ProjectFile> findByProjectIdOrderByUploadedAtAsc(UUID projectId);

    long countByProjectId(UUID projectId);
}
