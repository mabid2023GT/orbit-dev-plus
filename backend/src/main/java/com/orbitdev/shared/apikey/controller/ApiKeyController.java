package com.orbitdev.shared.apikey.controller;

import com.orbitdev.shared.apikey.dto.ApiKeyResponse;
import com.orbitdev.shared.apikey.dto.ConnectKeyRequest;
import com.orbitdev.shared.apikey.dto.ConnectKeyResponse;
import com.orbitdev.shared.apikey.service.ApiKeyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping("/connect")
    public ResponseEntity<Map<String, Object>> connectKey(@Valid @RequestBody ConnectKeyRequest request) {
        ConnectKeyResponse response = apiKeyService.connectKey(request.apiKey());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("data", response));
    }

    @PostMapping("/{id}/disconnect")
    public ResponseEntity<Map<String, Object>> disconnectKey(@PathVariable Long id) {
        ApiKeyResponse response = apiKeyService.disconnectKey(id);
        return ResponseEntity.ok(Map.of("data", response));
    }

    @PostMapping("/{id}/reconnect")
    public ResponseEntity<Map<String, Object>> reconnectKey(@PathVariable Long id) {
        ConnectKeyResponse response = apiKeyService.reconnectKey(id);
        return ResponseEntity.ok(Map.of("data", response));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listKeys() {
        List<ApiKeyResponse> keys = apiKeyService.listKeys();
        return ResponseEntity.ok(Map.of("data", keys));
    }

    @GetMapping("/active")
    public ResponseEntity<Map<String, Object>> getActiveKey() {
        ApiKeyResponse active = apiKeyService.getActiveKeyInfo();
        Map<String, Object> body = new HashMap<>();
        body.put("data", active);
        return ResponseEntity.ok(body);
    }
}
