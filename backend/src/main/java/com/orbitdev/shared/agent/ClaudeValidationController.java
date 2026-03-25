package com.orbitdev.shared.agent;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/claude")
public class ClaudeValidationController {

    private final ClaudeValidationService claudeValidationService;

    public ClaudeValidationController(ClaudeValidationService claudeValidationService) {
        this.claudeValidationService = claudeValidationService;
    }

    @PostMapping("/validate")
    public ResponseEntity<Map<String, Object>> validate(@RequestBody Map<String, String> request) {
        String apiKey = request.get("apiKey");
        Map<String, Object> result = claudeValidationService.validate(apiKey);
        return ResponseEntity.ok(Map.of("data", result));
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        Map<String, Object> status = claudeValidationService.getStatus();
        return ResponseEntity.ok(Map.of("data", status));
    }
}
