package com.orbitdev.shared.requirements.controller;

import com.orbitdev.shared.requirements.dto.RequirementRevisionRequest;
import com.orbitdev.shared.requirements.model.ProjectRequirement;
import com.orbitdev.shared.requirements.model.RequirementVersion;
import com.orbitdev.shared.requirements.service.RequirementsExtractionService;
import com.orbitdev.shared.requirements.service.RequirementsExtractionService.ConfirmResult;
import com.orbitdev.shared.requirements.service.RequirementsExtractionService.ExtractionResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/projects/{projectId}/requirements")
public class RequirementsController {

    private final RequirementsExtractionService extractionService;

    public RequirementsController(RequirementsExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    @PostMapping("/extract")
    public ResponseEntity<Map<String, Object>> extract(@PathVariable UUID projectId) {
        ExtractionResult result = extractionService.extractRequirements(projectId);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("data", toResponse(result)));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getExisting(@PathVariable UUID projectId) {
        ExtractionResult result = extractionService.getExistingRequirements(projectId);
        if (result == null) {
            return ResponseEntity.ok(Map.of("data", Collections.emptyMap()));
        }
        return ResponseEntity.ok(Map.of("data", toResponse(result)));
    }

    @PostMapping("/revise")
    public ResponseEntity<Map<String, Object>> revise(
            @PathVariable UUID projectId,
            @Valid @RequestBody RequirementRevisionRequest request) {
        ExtractionResult result = extractionService.reviseRequirements(projectId, request.feedback());
        return ResponseEntity.ok(Map.of("data", toResponse(result)));
    }

    @PostMapping("/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@PathVariable UUID projectId) {
        ConfirmResult result = extractionService.confirmRequirements(projectId);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("version", result.versionNumber());
        response.put("totalRequirements", result.totalRequirements());
        response.put("confirmedAt", result.confirmedAt() != null ? result.confirmedAt().toString() : null);
        if (result.cascadeImpact() != null && result.cascadeImpact().totalAffectedPhases() > 0) {
            response.put("cascadeImpact", result.cascadeImpact());
        }
        return ResponseEntity.ok(Map.of("data", response));
    }

    @GetMapping("/versions")
    public ResponseEntity<Map<String, Object>> listVersions(@PathVariable UUID projectId) {
        List<RequirementVersion> versions = extractionService.listVersions(projectId);
        List<Map<String, Object>> versionList = versions.stream()
                .map(this::toVersionResponse)
                .toList();
        return ResponseEntity.ok(Map.of("data", versionList));
    }

    @GetMapping("/versions/{versionNumber}")
    public ResponseEntity<Map<String, Object>> getVersion(
            @PathVariable UUID projectId,
            @PathVariable int versionNumber) {
        ExtractionResult result = extractionService.getVersionRequirements(projectId, versionNumber);
        return ResponseEntity.ok(Map.of("data", toResponse(result)));
    }

    private Map<String, Object> toResponse(ExtractionResult result) {
        Map<String, Object> response = new LinkedHashMap<>();

        if (result.version() != null) {
            response.put("version", toVersionResponse(result.version()));
        }

        List<Map<String, Object>> requirements = result.requirements().stream()
                .map(this::toRequirementResponse)
                .toList();
        response.put("requirements", requirements);

        if (result.coverageReport() != null) {
            response.put("coverageReport", result.coverageReport());
        }

        if (result.reviewSessionId() != null) {
            response.put("reviewSessionId", result.reviewSessionId().toString());
        }

        return response;
    }

    private Map<String, Object> toVersionResponse(RequirementVersion version) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("version", version.getVersion());
        map.put("status", version.getStatus().name());
        map.put("totalRequirements", version.getTotalRequirements());
        map.put("confirmedAt", version.getConfirmedAt() != null ? version.getConfirmedAt().toString() : null);
        map.put("createdAt", version.getCreatedAt() != null ? version.getCreatedAt().toString() : null);
        if (version.getChangeSummary() != null) {
            map.put("changeSummary", version.getChangeSummary());
        }
        if (version.getChangeMagnitude() != null) {
            map.put("changeMagnitude", version.getChangeMagnitude().name());
        }
        return map;
    }

    private Map<String, Object> toRequirementResponse(ProjectRequirement req) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", req.getId().toString());
        map.put("category", req.getCategory().name());
        map.put("title", req.getTitle());
        map.put("description", req.getDescription());
        map.put("priority", req.getPriority().name());
        if (req.getSourceReference() != null) {
            map.put("sourceReference", req.getSourceReference());
        }
        map.put("displayOrder", req.getDisplayOrder());
        return map;
    }
}
