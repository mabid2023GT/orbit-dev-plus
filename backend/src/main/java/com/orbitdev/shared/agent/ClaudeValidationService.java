package com.orbitdev.shared.agent;

import com.orbitdev.config.ClaudeConfig;
import com.orbitdev.shared.apikey.dto.ApiKeyResponse;
import com.orbitdev.shared.apikey.service.ApiKeyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ClaudeValidationService {

    private static final Logger log = LoggerFactory.getLogger(ClaudeValidationService.class);

    private final ClaudeConfig claudeConfig;
    private final ClaudeApiClient claudeApiClient;

    private boolean validated = false;
    private Instant validatedAt;

    public ClaudeValidationService(ClaudeConfig claudeConfig, @Lazy ClaudeApiClient claudeApiClient) {
        this.claudeConfig = claudeConfig;
        this.claudeApiClient = claudeApiClient;
    }

    public Map<String, Object> validate(String apiKey) {
        List<Map<String, Object>> checks = new ArrayList<>();

        // Step 1: Key format
        boolean keyFormatOk = apiKey != null && apiKey.startsWith("sk-ant-");
        checks.add(checkResult(1, "Key format", keyFormatOk, keyFormatOk ? null : "Invalid API key format — must start with 'sk-ant-'"));
        if (!keyFormatOk) {
            addSkippedChecks(checks, 2, 4);
            validated = false;
            return buildResult(false, checks);
        }

        // Step 2: Authentication — test call using the provided key
        try {
            claudeApiClient.sendMessageWithKey(apiKey, "You are a test.", "Reply with the word 'ok'.", 10);
            checks.add(checkResult(2, "Authentication", true, null));
        } catch (Exception e) {
            checks.add(checkResult(2, "Authentication", false, "API key is invalid or expired"));
            addSkippedChecks(checks, 3, 4);
            validated = false;
            return buildResult(false, checks);
        }

        // Step 3: Model available (the test call above already used the configured model)
        checks.add(checkResult(3, "Model available", true, null));

        // Step 4: Billing active (if we got here, billing is active — 402 would have thrown in step 2)
        checks.add(checkResult(4, "Billing active", true, null));

        validated = true;
        validatedAt = Instant.now();

        return buildResult(true, checks);
    }

    public Map<String, Object> getStatus() {
        return Map.of(
                "connected", validated,
                "validated", validated,
                "model", claudeConfig.getModel(),
                "validatedAt", validatedAt != null ? validatedAt.toString() : ""
        );
    }

    public boolean isValidated() {
        return validated;
    }

    private Map<String, Object> checkResult(int step, String name, boolean passed, String message) {
        return Map.of(
                "step", step,
                "name", name,
                "passed", passed,
                "message", message != null ? message : ""
        );
    }

    private void addSkippedChecks(List<Map<String, Object>> checks, int from, int to) {
        String[] names = {"", "Key format", "Authentication", "Model available", "Billing active"};
        for (int i = from; i <= to; i++) {
            checks.add(checkResult(i, names[i], false, "Skipped — previous check failed"));
        }
    }

    private Map<String, Object> buildResult(boolean validated, List<Map<String, Object>> checks) {
        return Map.of(
                "validated", validated,
                "model", claudeConfig.getModel(),
                "checks", checks
        );
    }
}
