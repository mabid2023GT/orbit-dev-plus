package com.orbitdev.shared.apikey.controller;

import com.orbitdev.shared.apikey.dto.ActiveProcessesResponse;
import com.orbitdev.shared.apikey.service.PlatformStatusService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/platform")
public class PlatformController {

    private final PlatformStatusService platformStatusService;

    public PlatformController(PlatformStatusService platformStatusService) {
        this.platformStatusService = platformStatusService;
    }

    @GetMapping("/active-processes")
    public ResponseEntity<Map<String, Object>> getActiveProcesses() {
        ActiveProcessesResponse response = platformStatusService.checkActiveProcesses();
        return ResponseEntity.ok(Map.of("data", response));
    }
}
