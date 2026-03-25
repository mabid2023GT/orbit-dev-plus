package com.orbitdev.shared.apikey.service;

import com.orbitdev.shared.agent.ClaudeValidationService;
import com.orbitdev.shared.apikey.dto.ApiKeyResponse;
import com.orbitdev.shared.apikey.dto.ConnectKeyResponse;
import com.orbitdev.shared.apikey.model.ApiKey;
import com.orbitdev.shared.apikey.model.ApiKeyStatus;
import com.orbitdev.shared.apikey.repository.ApiKeyRepository;
import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.exception.NotFoundException;
import com.orbitdev.shared.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;
    private final EncryptionService encryptionService;
    private final ClaudeValidationService claudeValidationService;
    private final PlatformStatusService platformStatusService;

    public ApiKeyService(ApiKeyRepository apiKeyRepository,
                         EncryptionService encryptionService,
                         ClaudeValidationService claudeValidationService,
                         PlatformStatusService platformStatusService) {
        this.apiKeyRepository = apiKeyRepository;
        this.encryptionService = encryptionService;
        this.claudeValidationService = claudeValidationService;
        this.platformStatusService = platformStatusService;
    }

    @Transactional
    public ConnectKeyResponse connectKey(String apiKey) {
        if (apiKeyRepository.existsByStatus(ApiKeyStatus.ACTIVE)) {
            throw new ConflictException("CONFLICT",
                    "An API key is already connected. Disconnect the current key first.");
        }

        Map<String, Object> validationResult = claudeValidationService.validate(apiKey);
        boolean validated = (boolean) validationResult.get("validated");
        if (!validated) {
            throw new ValidationException("CLAUDE_AUTH_FAILED", "API key validation failed");
        }

        ApiKey entity = new ApiKey();
        entity.setProvider("CLAUDE");
        entity.setKeyEncrypted(encryptionService.encrypt(apiKey));
        entity.setKeyHint(generateKeyHint(apiKey));
        entity.setStatus(ApiKeyStatus.ACTIVE);
        entity.setConnectedAt(Instant.now());

        entity = apiKeyRepository.save(entity);

        return new ConnectKeyResponse(ApiKeyResponse.from(entity), validationResult);
    }

    @Transactional
    public ApiKeyResponse disconnectKey(Long keyId) {
        ApiKey apiKey = findKeyOrThrow(keyId);

        if (apiKey.getStatus() != ApiKeyStatus.ACTIVE) {
            throw new ValidationException("VALIDATION_ERROR", "Key is not currently active");
        }
        if (platformStatusService.hasActiveProcesses()) {
            throw new ConflictException("CONFLICT",
                    "Cannot disconnect while processes are running. Wait for active operations to finish.");
        }

        apiKey.setStatus(ApiKeyStatus.DISCONNECTED);
        apiKey.setDisconnectedAt(Instant.now());
        apiKeyRepository.save(apiKey);

        return ApiKeyResponse.from(apiKey);
    }

    @Transactional
    public ConnectKeyResponse reconnectKey(Long keyId) {
        ApiKey apiKey = findKeyOrThrow(keyId);

        if (apiKey.getStatus() == ApiKeyStatus.REVOKED) {
            throw new ValidationException("VALIDATION_ERROR", "Cannot reconnect a revoked key");
        }
        if (apiKey.getStatus() != ApiKeyStatus.DISCONNECTED) {
            throw new ValidationException("VALIDATION_ERROR", "Key is not in disconnected state");
        }
        if (apiKeyRepository.existsByStatus(ApiKeyStatus.ACTIVE)) {
            throw new ConflictException("CONFLICT",
                    "Another API key is already connected. Disconnect it first.");
        }
        if (platformStatusService.hasActiveProcesses()) {
            throw new ConflictException("CONFLICT",
                    "Cannot reconnect while processes are running.");
        }

        String plainKey = encryptionService.decrypt(apiKey.getKeyEncrypted());
        Map<String, Object> validationResult = claudeValidationService.validate(plainKey);
        boolean validated = (boolean) validationResult.get("validated");
        if (!validated) {
            throw new ValidationException("CLAUDE_AUTH_FAILED",
                    "Key validation failed — key may have been revoked on Anthropic's side");
        }

        apiKey.setStatus(ApiKeyStatus.ACTIVE);
        apiKey.setConnectedAt(Instant.now());
        apiKeyRepository.save(apiKey);

        return new ConnectKeyResponse(ApiKeyResponse.from(apiKey), validationResult);
    }

    public String getActiveKey() {
        ApiKey apiKey = apiKeyRepository.findByStatus(ApiKeyStatus.ACTIVE)
                .orElseThrow(() -> new ConflictException("CLAUDE_NOT_CONNECTED",
                        "No active Claude API key — connect one in Settings"));
        return encryptionService.decrypt(apiKey.getKeyEncrypted());
    }

    public ApiKeyResponse getActiveKeyInfo() {
        return apiKeyRepository.findByStatus(ApiKeyStatus.ACTIVE)
                .map(ApiKeyResponse::from)
                .orElse(null);
    }

    public List<ApiKeyResponse> listKeys() {
        return apiKeyRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(ApiKeyResponse::from)
                .toList();
    }

    @Transactional
    public void revokeKey(Long keyId) {
        ApiKey apiKey = findKeyOrThrow(keyId);
        apiKey.setStatus(ApiKeyStatus.REVOKED);
        apiKeyRepository.save(apiKey);
    }

    @Transactional
    public void markFirstUsed(Long keyId) {
        ApiKey apiKey = findKeyOrThrow(keyId);
        if (apiKey.getFirstUsedAt() == null) {
            apiKey.setFirstUsedAt(Instant.now());
            apiKeyRepository.save(apiKey);
        }
    }

    public Long getActiveKeyId() {
        return apiKeyRepository.findByStatus(ApiKeyStatus.ACTIVE)
                .map(ApiKey::getId)
                .orElse(null);
    }

    private ApiKey findKeyOrThrow(Long keyId) {
        return apiKeyRepository.findById(keyId)
                .orElseThrow(() -> new NotFoundException("NOT_FOUND", "API key not found"));
    }

    private String generateKeyHint(String apiKey) {
        if (apiKey.length() <= 4) {
            return apiKey;
        }
        String last4 = apiKey.substring(apiKey.length() - 4);
        return "sk-ant-\u2022\u2022\u2022\u2022\u2022" + last4;
    }
}
