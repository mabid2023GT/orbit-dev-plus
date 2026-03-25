package com.orbitdev.feature.planner.controller;

import com.orbitdev.feature.planner.dto.PlanRevisionRequest;
import com.orbitdev.feature.planner.service.EpicEnrichmentOrchestrator;
import com.orbitdev.feature.planner.service.PreDevPlannerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/planner")
public class PlannerController {

    private final PreDevPlannerService preDevPlannerService;

    public PlannerController(PreDevPlannerService preDevPlannerService) {
        this.preDevPlannerService = preDevPlannerService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getExistingPlan(@PathVariable UUID projectId) {
        PreDevPlannerService.DevPlanResponse response = preDevPlannerService.getExistingPlan(projectId);
        return ResponseEntity.ok(Map.of("data", response != null ? response : Map.of()));
    }

    @GetMapping("/progress")
    public ResponseEntity<Map<String, Object>> getEnrichmentProgress(@PathVariable UUID projectId) {
        EpicEnrichmentOrchestrator.EnrichmentProgress progress =
                preDevPlannerService.getEnrichmentProgress(projectId);
        return ResponseEntity.ok(Map.of("data", progress));
    }

    @PostMapping("/generate")
    public ResponseEntity<Map<String, Object>> generate(@PathVariable UUID projectId) {
        PreDevPlannerService.DevPlanResponse response = preDevPlannerService.generate(projectId);
        return ResponseEntity.ok(Map.of("data", response));
    }

    @PostMapping("/revise")
    public ResponseEntity<Map<String, Object>> revise(
            @PathVariable UUID projectId,
            @Valid @RequestBody PlanRevisionRequest request) {
        PreDevPlannerService.DevPlanResponse response =
                preDevPlannerService.revise(projectId, request.feedback());
        return ResponseEntity.ok(Map.of("data", response));
    }

    @PostMapping("/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@PathVariable UUID projectId) {
        PreDevPlannerService.ConfirmResponse response = preDevPlannerService.confirm(projectId);
        return ResponseEntity.ok(Map.of("data", response));
    }
}
