package com.orbitdev.shared.requirements.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orbitdev.shared.agent.AgentPromptBuilder;
import com.orbitdev.shared.agent.AgentResponse;
import com.orbitdev.shared.agent.ClaudeApiClient;
import com.orbitdev.shared.exception.ClaudeApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class RequirementsAgentService {

    private static final Logger log = LoggerFactory.getLogger(RequirementsAgentService.class);

    private static final int EXTRACTION_MAX_TOKENS = 8192;
    private static final int MERGE_INITIAL_MAX_TOKENS = 16384;
    private static final int MERGE_MAX_TOKEN_LIMIT = 65536;
    private static final int VERIFICATION_MAX_TOKENS = 4096;
    private static final int REVISION_INITIAL_MAX_TOKENS = 16384;
    private static final int REVISION_MAX_TOKEN_LIMIT = 65536;
    private static final int MAX_TRUNCATION_RETRIES = 2;

    private final ClaudeApiClient claudeApiClient;
    private final AgentPromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;

    public RequirementsAgentService(ClaudeApiClient claudeApiClient, AgentPromptBuilder promptBuilder,
                                     ObjectMapper objectMapper) {
        this.claudeApiClient = claudeApiClient;
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    /**
     * Extracts requirements from a single chunk of product documentation.
     * System prompt is cached across chunks — subsequent chunks hit the cache.
     */
    public AgentResult extractFromChunk(String chunkText, int chunkIndex, int totalChunks, String projectName) {
        String systemPrompt = promptBuilder.buildRequirementExtractionSystemPrompt();
        String cacheableContent = promptBuilder.buildRequirementExtractionChunkContent(
                chunkText, chunkIndex, totalChunks, projectName);

        return callAgent(systemPrompt, cacheableContent, null, EXTRACTION_MAX_TOKENS, false);
    }

    /**
     * Merges requirement extractions from multiple chunks into a single unified set.
     * Supports auto-retry with doubled max_tokens on truncation.
     */
    public AgentResult mergeExtractions(String extractionsJson, String projectName, String projectDescription) {
        String systemPrompt = promptBuilder.buildRequirementMergeSystemPrompt();
        String cacheableContent = promptBuilder.buildRequirementMergeContent(
                extractionsJson, projectName, projectDescription);

        return callAgent(systemPrompt, cacheableContent, null, MERGE_INITIAL_MAX_TOKENS, true);
    }

    /**
     * Verifies completeness by comparing extracted requirements against source document topics.
     */
    public AgentResult verifyCompleteness(String requirementsJson, String fileSummaries) {
        String systemPrompt = promptBuilder.buildRequirementVerificationSystemPrompt();
        String cacheableContent = promptBuilder.buildRequirementVerificationContent(requirementsJson, fileSummaries);

        return callAgent(systemPrompt, cacheableContent, null, VERIFICATION_MAX_TOKENS, false);
    }

    /**
     * Revises requirements based on user feedback. Current requirements are cached (static),
     * feedback is dynamic (not cached).
     * Supports auto-retry with doubled max_tokens on truncation.
     */
    public AgentResult reviseRequirements(String currentRequirementsJson, String userFeedback) {
        String systemPrompt = promptBuilder.buildRequirementRevisionSystemPrompt();
        String cacheableContent = promptBuilder.buildRequirementRevisionStaticContent(currentRequirementsJson);
        String dynamicContent = promptBuilder.buildRequirementRevisionDynamicContent(userFeedback);

        return callAgent(systemPrompt, cacheableContent, dynamicContent, REVISION_INITIAL_MAX_TOKENS, true);
    }

    private AgentResult callAgent(String systemPrompt, String cacheableContent, String dynamicContent,
                                   int initialMaxTokens, boolean allowTruncationRetry) {
        int maxTokens = initialMaxTokens;
        int maxRetries = allowTruncationRetry ? MAX_TRUNCATION_RETRIES : 0;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            AgentResponse response = claudeApiClient.sendMessageWithCaching(
                    systemPrompt, cacheableContent, dynamicContent, maxTokens);

            if (response.wasTruncated() && attempt < maxRetries) {
                int limit = allowTruncationRetry ? MERGE_MAX_TOKEN_LIMIT : initialMaxTokens;
                maxTokens = Math.min(maxTokens * 2, limit);
                log.warn("Claude response truncated (used {} output tokens). Retrying with maxTokens={}",
                        response.outputTokens(), maxTokens);
                continue;
            }

            if (response.wasTruncated()) {
                log.error("Claude response still truncated after {} retries at maxTokens={}", maxRetries, maxTokens);
                throw ClaudeApiException.invalidResponse(
                        "The response was too large to complete. Try reducing the input size.");
            }

            String content = response.content().trim();
            content = stripCodeFences(content);

            try {
                JsonNode parsed = objectMapper.readTree(content);
                return new AgentResult(content, parsed, response.inputTokens(), response.outputTokens(),
                        response.cacheCreationInputTokens(), response.cacheReadInputTokens());
            } catch (Exception e) {
                log.error("Failed to parse requirements agent response (length={}): {}", content.length(), content);
                throw ClaudeApiException.invalidResponse("Agent produced an invalid response. Please try again.");
            }
        }

        throw ClaudeApiException.invalidResponse("Agent produced an invalid response. Please try again.");
    }

    private String stripCodeFences(String content) {
        content = content.replaceAll("^```(?:json|JSON)?\\s*\\n?", "");
        content = content.replaceAll("\\n?\\s*```$", "");
        content = content.trim();

        int jsonStart = content.indexOf('{');
        int jsonEnd = content.lastIndexOf('}');
        if (jsonStart >= 0 && jsonEnd > jsonStart) {
            content = content.substring(jsonStart, jsonEnd + 1);
        }

        return content;
    }

    public record AgentResult(
            String rawJson,
            JsonNode parsed,
            int inputTokens,
            int outputTokens,
            int cacheCreationInputTokens,
            int cacheReadInputTokens
    ) {}
}
