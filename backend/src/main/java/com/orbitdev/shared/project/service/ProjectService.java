package com.orbitdev.shared.project.service;

import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.exception.NotFoundException;
import com.orbitdev.shared.project.model.Project;
import com.orbitdev.shared.project.model.ProjectPhase;
import com.orbitdev.shared.project.repository.ProjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;

    public ProjectService(ProjectRepository projectRepository) {
        this.projectRepository = projectRepository;
    }

    @Transactional
    public Project createProject(String name, String description) {
        Project project = new Project();
        project.setName(name);
        project.setDescription(description);
        return projectRepository.save(project);
    }

    public List<Project> listProjects() {
        return projectRepository.findAllByDeletedAtIsNullOrderByCreatedAtDesc();
    }

    public Project getProject(UUID projectId) {
        return projectRepository.findByIdAndDeletedAtIsNull(projectId)
                .orElseThrow(() -> new NotFoundException("PROJECT_NOT_FOUND",
                        "Project not found: " + projectId));
    }

    @Transactional
    public void deleteProject(UUID projectId) {
        Project project = getProject(projectId);
        if (project.getPhase() == ProjectPhase.DEVELOPMENT) {
            // TODO: check if pipeline is actively running once DevAgentOrchestrator exists
        }
        project.setDeletedAt(Instant.now());
        projectRepository.save(project);
    }

    @Transactional
    public Project advancePhase(UUID projectId, ProjectPhase expectedCurrent, ProjectPhase next) {
        Project project = getProject(projectId);
        if (project.getPhase() != expectedCurrent) {
            throw new ConflictException("PHASE_NOT_READY",
                    "Project is in phase " + project.getPhase() + ", expected " + expectedCurrent);
        }
        project.setPhase(next);
        return projectRepository.save(project);
    }

    public void validatePhase(UUID projectId, ProjectPhase expected) {
        Project project = getProject(projectId);
        if (project.getPhase() != expected) {
            throw new ConflictException("PHASE_NOT_READY",
                    "Project is in phase " + project.getPhase() + ", expected " + expected);
        }
    }

    public long countDeletedProjects() {
        return projectRepository.countByDeletedAtIsNotNull();
    }
}
