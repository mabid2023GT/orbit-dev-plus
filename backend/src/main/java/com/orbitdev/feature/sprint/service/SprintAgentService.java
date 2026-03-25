package com.orbitdev.feature.sprint.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orbitdev.shared.agent.AgentPromptBuilder;
import com.orbitdev.shared.agent.AgentResponse;
import com.orbitdev.shared.agent.ClaudeApiClient;
import com.orbitdev.shared.exception.ClaudeApiException;
import com.orbitdev.shared.requirements.model.ProjectRequirement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SprintAgentService {

    private static final Logger log = LoggerFactory.getLogger(SprintAgentService.class);

    private final ClaudeApiClient claudeApiClient;
    private final AgentPromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;

    public SprintAgentService(ClaudeApiClient claudeApiClient, AgentPromptBuilder promptBuilder, ObjectMapper objectMapper) {
        this.claudeApiClient = claudeApiClient;
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    public SprintAgentResult generate(List<ProjectRequirement> requirements, int versionNumber, String projectDescription) {
        String systemPrompt = promptBuilder.buildSprintPlannerSystemPrompt();
        String cacheableContent = promptBuilder.buildSprintPlannerStaticContent(requirements, versionNumber, projectDescription);

        return callAgent(systemPrompt, cacheableContent, null);
    }

    public SprintAgentResult revise(List<ProjectRequirement> requirements, int versionNumber,
                                     String projectDescription, String previousOutput, String feedback) {
        String systemPrompt = promptBuilder.buildSprintPlannerSystemPrompt();
        String cacheableContent = promptBuilder.buildSprintPlannerStaticContent(requirements, versionNumber, projectDescription);
        String dynamicContent = promptBuilder.buildSprintPlannerRevisionContent(previousOutput, feedback);

        return callAgent(systemPrompt, cacheableContent, dynamicContent);
    }

    private static final int INITIAL_MAX_TOKENS = 16384;
    private static final int MAX_TOKEN_LIMIT = 65536;
    private static final int MAX_TRUNCATION_RETRIES = 2;

    private SprintAgentResult callAgent(String systemPrompt, String cacheableContent, String dynamicContent) {
        int maxTokens = INITIAL_MAX_TOKENS;

        for (int attempt = 0; attempt <= MAX_TRUNCATION_RETRIES; attempt++) {
            AgentResponse response = claudeApiClient.sendMessageWithCaching(
                    systemPrompt, cacheableContent, dynamicContent, maxTokens);

            if (response.wasTruncated() && attempt < MAX_TRUNCATION_RETRIES) {
                maxTokens = Math.min(maxTokens * 2, MAX_TOKEN_LIMIT);
                log.warn("Claude response truncated (used {} output tokens). Retrying with maxTokens={}",
                        response.outputTokens(), maxTokens);
                continue;
            }

            if (response.wasTruncated()) {
                log.error("Claude response still truncated after {} retries at maxTokens={}",
                        MAX_TRUNCATION_RETRIES, maxTokens);
                throw ClaudeApiException.invalidResponse(
                        "The project is too large for a single generation pass. Try simplifying the product description.");
            }

            String content = response.content().trim();
            content = stripCodeFences(content);

            try {
                JsonNode parsed = objectMapper.readTree(content);
                return new SprintAgentResult(content, parsed, response.inputTokens(), response.outputTokens(),
                        response.cacheCreationInputTokens(), response.cacheReadInputTokens());
            } catch (Exception e) {
                log.error("Failed to parse sprint agent response (length={}): {}", content.length(), content);
                throw ClaudeApiException.invalidResponse("Agent produced an invalid response. Please try again.");
            }
        }

        throw ClaudeApiException.invalidResponse("Agent produced an invalid response. Please try again.");
    }

    private String stripCodeFences(String content) {
        // Remove opening fence: ```json, ```JSON, ``` with optional whitespace/newlines
        content = content.replaceAll("^```(?:json|JSON)?\\s*\\n?", "");
        // Remove closing fence
        content = content.replaceAll("\\n?\\s*```$", "");
        content = content.trim();

        // If Claude added text before the JSON, extract just the JSON object
        int jsonStart = content.indexOf('{');
        int jsonEnd = content.lastIndexOf('}');
        if (jsonStart >= 0 && jsonEnd > jsonStart) {
            content = content.substring(jsonStart, jsonEnd + 1);
        }

        return content;
    }

    public record SprintAgentResult(
            String rawJson,
            JsonNode parsed,
            int inputTokens,
            int outputTokens,
            int cacheCreationInputTokens,
            int cacheReadInputTokens
    ) {}
}
