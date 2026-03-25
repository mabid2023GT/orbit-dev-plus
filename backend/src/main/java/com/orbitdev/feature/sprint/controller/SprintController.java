package com.orbitdev.feature.sprint.controller;

import com.orbitdev.feature.sprint.dto.SprintPlanResponse;
import com.orbitdev.feature.sprint.dto.SprintRevisionRequest;
import com.orbitdev.feature.sprint.service.SprintPlannerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/sprint")
public class SprintController {

    private final SprintPlannerService sprintPlannerService;

    public SprintController(SprintPlannerService sprintPlannerService) {
        this.sprintPlannerService = sprintPlannerService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getExistingPlan(@PathVariable UUID projectId) {
        SprintPlanResponse response = sprintPlannerService.getExistingPlan(projectId);
        return ResponseEntity.ok(Map.of("data", response != null ? response : Map.of()));
    }

    @PostMapping("/generate")
    public ResponseEntity<Map<String, Object>> generate(@PathVariable UUID projectId) {
        SprintPlanResponse response = sprintPlannerService.generate(projectId);
        return ResponseEntity.ok(Map.of("data", response));
    }

    @PostMapping("/revise")
    public ResponseEntity<Map<String, Object>> revise(
            @PathVariable UUID projectId,
            @Valid @RequestBody SprintRevisionRequest request) {
        SprintPlanResponse response = sprintPlannerService.revise(projectId, request.feedback());
        return ResponseEntity.ok(Map.of("data", response));
    }

    @PostMapping("/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@PathVariable UUID projectId) {
        SprintPlannerService.ConfirmResponse response = sprintPlannerService.confirm(projectId);
        return ResponseEntity.ok(Map.of("data", response));
    }
}
