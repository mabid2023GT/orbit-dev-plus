package com.orbitdev.feature.adr.controller;

import com.orbitdev.feature.adr.dto.AdrResponse;
import com.orbitdev.feature.adr.dto.AdrRevisionRequest;
import com.orbitdev.feature.adr.service.AdrGeneratorService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/adr")
public class AdrController {

    private final AdrGeneratorService adrGeneratorService;

    public AdrController(AdrGeneratorService adrGeneratorService) {
        this.adrGeneratorService = adrGeneratorService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getExistingAdrs(@PathVariable UUID projectId) {
        AdrResponse response = adrGeneratorService.getExistingAdrs(projectId);
        return ResponseEntity.ok(Map.of("data", response != null ? response : Map.of()));
    }

    @PostMapping("/generate")
    public ResponseEntity<Map<String, Object>> generate(@PathVariable UUID projectId) {
        AdrResponse response = adrGeneratorService.generate(projectId);
        return ResponseEntity.ok(Map.of("data", response));
    }

    @PostMapping("/revise")
    public ResponseEntity<Map<String, Object>> revise(
            @PathVariable UUID projectId,
            @Valid @RequestBody AdrRevisionRequest request) {
        AdrResponse response = adrGeneratorService.revise(projectId, request.feedback());
        return ResponseEntity.ok(Map.of("data", response));
    }

    @PostMapping("/confirm")
    public ResponseEntity<Map<String, Object>> confirm(@PathVariable UUID projectId) {
        AdrGeneratorService.ConfirmResponse response = adrGeneratorService.confirm(projectId);
        return ResponseEntity.ok(Map.of("data", response));
    }
}
