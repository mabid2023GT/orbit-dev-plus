package com.orbitdev.shared.project.controller;

import com.orbitdev.shared.project.dto.CreateProjectRequest;
import com.orbitdev.shared.project.dto.ProjectListResponse;
import com.orbitdev.shared.project.dto.ProjectResponse;
import com.orbitdev.shared.project.model.Project;
import com.orbitdev.shared.project.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createProject(@Valid @RequestBody CreateProjectRequest request) {
        Project project = projectService.createProject(request.name(), request.description());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("data", ProjectResponse.from(project)));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listProjects() {
        List<ProjectListResponse> projects = projectService.listProjects().stream()
                .map(p -> ProjectListResponse.from(p, 0)) // TODO: add ticket count once TicketRepository exists
                .toList();
        return ResponseEntity.ok(Map.of("data", projects));
    }

    @GetMapping("/{projectId}")
    public ResponseEntity<Map<String, Object>> getProject(@PathVariable UUID projectId) {
        Project project = projectService.getProject(projectId);
        return ResponseEntity.ok(Map.of("data", ProjectResponse.from(project)));
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> deleteProject(@PathVariable UUID projectId) {
        projectService.deleteProject(projectId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getProjectStats() {
        long deletedCount = projectService.countDeletedProjects();
        return ResponseEntity.ok(Map.of("data", Map.of("deletedProjects", deletedCount)));
    }
}
