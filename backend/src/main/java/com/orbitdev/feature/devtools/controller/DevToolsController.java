package com.orbitdev.feature.devtools.controller;

import com.orbitdev.shared.agent.ClaudeApiClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/dev")
public class DevToolsController {

    private final ClaudeApiClient claudeApiClient;

    public DevToolsController(ClaudeApiClient claudeApiClient) {
        this.claudeApiClient = claudeApiClient;
    }

    @GetMapping("/claude-toggle")
    public ResponseEntity<Map<String, Object>> getClaudeToggle() {
        return ResponseEntity.ok(Map.of("enabled", claudeApiClient.isClaudeEnabled()));
    }

    @PostMapping("/claude-toggle")
    public ResponseEntity<Map<String, Object>> setClaudeToggle(@RequestBody Map<String, Boolean> body) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"));
        claudeApiClient.setClaudeEnabled(enabled);
        return ResponseEntity.ok(Map.of("enabled", claudeApiClient.isClaudeEnabled()));
    }
}
