package com.orbitdev.shared.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orbitdev.config.ClaudeConfig;
import com.orbitdev.shared.apikey.service.ApiKeyService;
import com.orbitdev.shared.exception.ClaudeApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class ClaudeApiClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeApiClient.class);
    private static final String API_URL = "https://api.anthropic.com/v1/messages";
    private static final String API_VERSION = "2023-06-01";
    private static final int MAX_RETRIES = 3;

    private final HttpClient httpClient;
    private final ClaudeConfig claudeConfig;
    private final ObjectMapper objectMapper;
    private final ApiKeyService apiKeyService;

    private final AtomicBoolean claudeEnabled = new AtomicBoolean(true);

    @Value("${orbitdev.claude.disabled:false}")
    private boolean claudeDisabledDefault;

    public ClaudeApiClient(HttpClient httpClient, ClaudeConfig claudeConfig,
                           ObjectMapper objectMapper, ApiKeyService apiKeyService) {
        this.httpClient = httpClient;
        this.claudeConfig = claudeConfig;
        this.objectMapper = objectMapper;
        this.apiKeyService = apiKeyService;
    }

    @jakarta.annotation.PostConstruct
    void initClaudeToggle() {
        claudeEnabled.set(!claudeDisabledDefault);
        if (claudeDisabledDefault) {
            log.warn("Claude API is DISABLED via config — agent calls will be blocked");
        }
    }

    public boolean isClaudeEnabled() {
        return claudeEnabled.get();
    }

    public void setClaudeEnabled(boolean enabled) {
        boolean previous = claudeEnabled.getAndSet(enabled);
        if (previous != enabled) {
            log.warn("Claude API toggled: {} → {}", previous ? "ON" : "OFF", enabled ? "ON" : "OFF");
        }
    }

    /**
     * Primary method for all agent calls. Uses prompt caching for static content.
     *
     * @param systemPrompt     The system prompt (always cached)
     * @param cacheableContent Static context that doesn't change within a session
     *                         (structured requirements, confirmed backlog, ADRs).
     *                         Pass null or empty string if no cacheable content.
     * @param dynamicContent   Dynamic content that changes per call (user feedback,
     *                         revision instructions). Pass null or empty string if none.
     * @param maxTokens        Maximum tokens for Claude's response
     */
    public AgentResponse sendMessageWithCaching(String systemPrompt, String cacheableContent,
                                                 String dynamicContent, int maxTokens) {
        checkClaudeEnabled();
        String apiKey = apiKeyService.getActiveKey();
        String requestBody = buildCachedRequestBody(systemPrompt, cacheableContent, dynamicContent, maxTokens);
        return executeWithRetry(apiKey, requestBody, 0);
    }

    /**
     * Validation-only method. Uses an explicit API key (not from the database) and no caching.
     * Only used by ClaudeValidationService to test a key before it's stored.
     */
    public AgentResponse sendMessageWithKey(String apiKey, String systemPrompt, String userPrompt, int maxTokens) {
        checkClaudeEnabled();
        String requestBody = buildSimpleRequestBody(systemPrompt, userPrompt, maxTokens);
        return executeWithRetry(apiKey, requestBody, 0);
    }

    private void checkClaudeEnabled() {
        if (!claudeEnabled.get()) {
            log.warn("Claude API call blocked — Claude is currently disabled. Enable it in Dev Tools.");
            throw ClaudeApiException.disabled(
                    "Claude API is currently turned off. Go to Dev Tools to enable it. " +
                    "Note: enabling Claude will use your API key and charges will apply to your Anthropic account.");
        }
    }

    private AgentResponse executeWithRetry(String apiKey, String requestBody, int attempt) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", API_VERSION)
                    .timeout(Duration.ofSeconds(300))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            AgentResponse agentResponse = handleResponse(response, apiKey, requestBody, attempt);

            Long activeKeyId = apiKeyService.getActiveKeyId();
            if (activeKeyId != null) {
                apiKeyService.markFirstUsed(activeKeyId);
            }

            return agentResponse;

        } catch (java.net.http.HttpTimeoutException e) {
            if (attempt < 1) {
                log.warn("Claude API timeout, retrying (attempt {})", attempt + 1);
                return executeWithRetry(apiKey, requestBody, attempt + 1);
            }
            throw ClaudeApiException.timeout("Claude API call timed out after retries");
        } catch (ClaudeApiException e) {
            throw e;
        } catch (Exception e) {
            throw ClaudeApiException.apiError("Failed to call Claude API: " + e.getMessage());
        }
    }

    private AgentResponse handleResponse(HttpResponse<String> response, String apiKey,
                                          String requestBody, int attempt) {
        int statusCode = response.statusCode();

        if (statusCode == 200) {
            return parseSuccessResponse(response.body());
        }

        if (statusCode == 401) {
            Long activeKeyId = apiKeyService.getActiveKeyId();
            if (activeKeyId != null) {
                log.warn("Claude API returned 401 — revoking active key {}", activeKeyId);
                apiKeyService.revokeKey(activeKeyId);
            }
            throw ClaudeApiException.authFailed("API key expired — update in Settings");
        }

        if (statusCode == 402) {
            throw ClaudeApiException.billingInactive("Billing issue — check your Anthropic account");
        }

        if (statusCode == 429 && attempt < MAX_RETRIES) {
            long backoffMs = (long) Math.pow(2, attempt) * 1000;
            log.warn("Claude API rate limited, backing off {}ms (attempt {})", backoffMs, attempt + 1);
            try {
                Thread.sleep(backoffMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw ClaudeApiException.apiError("Interrupted during rate limit backoff");
            }
            return executeWithRetry(apiKey, requestBody, attempt + 1);
        }

        if (statusCode == 429) {
            throw ClaudeApiException.rateLimited("Claude API rate limit exceeded after retries");
        }

        if ((statusCode == 502 || statusCode == 500) && attempt < 1) {
            log.warn("Claude API server error ({}), retrying", statusCode);
            return executeWithRetry(apiKey, requestBody, attempt + 1);
        }

        throw ClaudeApiException.apiError("Claude API returned status " + statusCode);
    }

    private AgentResponse parseSuccessResponse(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);

            StringBuilder content = new StringBuilder();
            JsonNode contentArray = root.get("content");
            if (contentArray != null && contentArray.isArray()) {
                for (JsonNode block : contentArray) {
                    if ("text".equals(block.path("type").asText())) {
                        content.append(block.path("text").asText());
                    }
                }
            }

            String stopReason = root.path("stop_reason").asText("end_turn");

            JsonNode usage = root.get("usage");
            int inputTokens = usage != null ? usage.path("input_tokens").asInt(0) : 0;
            int outputTokens = usage != null ? usage.path("output_tokens").asInt(0) : 0;
            int cacheCreationTokens = usage != null ? usage.path("cache_creation_input_tokens").asInt(0) : 0;
            int cacheReadTokens = usage != null ? usage.path("cache_read_input_tokens").asInt(0) : 0;

            log.info("Claude API response — input: {}, output: {}, cacheCreation: {}, cacheRead: {}, stopReason: {}",
                    inputTokens, outputTokens, cacheCreationTokens, cacheReadTokens, stopReason);

            return new AgentResponse(content.toString(), inputTokens, outputTokens,
                    inputTokens + outputTokens, cacheCreationTokens, cacheReadTokens, stopReason);
        } catch (Exception e) {
            throw ClaudeApiException.invalidResponse("Failed to parse Claude API response: " + e.getMessage());
        }
    }

    /**
     * Builds a request body with prompt caching enabled.
     * System prompt is always cached. Cacheable content (static context) is cached.
     * Dynamic content (feedback, revisions) is NOT cached.
     */
    private String buildCachedRequestBody(String systemPrompt, String cacheableContent,
                                           String dynamicContent, int maxTokens) {
        try {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("model", claudeConfig.getModel());
            body.put("max_tokens", maxTokens);

            // System prompt as cached content block
            ArrayNode systemArray = body.putArray("system");
            ObjectNode systemBlock = systemArray.addObject();
            systemBlock.put("type", "text");
            systemBlock.put("text", systemPrompt);
            ObjectNode systemCacheControl = systemBlock.putObject("cache_control");
            systemCacheControl.put("type", "ephemeral");

            // User message with cacheable + dynamic content blocks
            ArrayNode messages = body.putArray("messages");
            ObjectNode userMessage = messages.addObject();
            userMessage.put("role", "user");

            ArrayNode userContent = userMessage.putArray("content");

            // Cacheable content block (static context — requirements, backlog, ADRs)
            if (cacheableContent != null && !cacheableContent.isBlank()) {
                ObjectNode cacheableBlock = userContent.addObject();
                cacheableBlock.put("type", "text");
                cacheableBlock.put("text", cacheableContent);
                ObjectNode cacheControl = cacheableBlock.putObject("cache_control");
                cacheControl.put("type", "ephemeral");
            }

            // Dynamic content block (feedback, revision instructions — NOT cached)
            if (dynamicContent != null && !dynamicContent.isBlank()) {
                ObjectNode dynamicBlock = userContent.addObject();
                dynamicBlock.put("type", "text");
                dynamicBlock.put("text", dynamicContent);
            }

            // If neither cacheable nor dynamic content was provided, add an empty user message
            // to avoid an empty content array (shouldn't happen in practice)
            if (userContent.isEmpty()) {
                ObjectNode fallbackBlock = userContent.addObject();
                fallbackBlock.put("type", "text");
                fallbackBlock.put("text", "(no input provided)");
            }

            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw ClaudeApiException.apiError("Failed to build request body: " + e.getMessage());
        }
    }

    /**
     * Simple request body without caching — used only for validation test calls.
     */
    private String buildSimpleRequestBody(String systemPrompt, String userPrompt, int maxTokens) {
        try {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("model", claudeConfig.getModel());
            body.put("max_tokens", maxTokens);
            body.put("system", systemPrompt);

            ArrayNode messages = body.putArray("messages");
            ObjectNode userMessage = messages.addObject();
            userMessage.put("role", "user");
            userMessage.put("content", userPrompt);

            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw ClaudeApiException.apiError("Failed to build request body: " + e.getMessage());
        }
    }
}
