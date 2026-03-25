package com.orbitdev.feature.adr.service;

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
public class AdrAgentService {

    private static final Logger log = LoggerFactory.getLogger(AdrAgentService.class);

    private final ClaudeApiClient claudeApiClient;
    private final AgentPromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;

    public AdrAgentService(ClaudeApiClient claudeApiClient, AgentPromptBuilder promptBuilder, ObjectMapper objectMapper) {
        this.claudeApiClient = claudeApiClient;
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    public AdrAgentResult generate(String confirmedBacklogJson, String projectName,
                                    String projectDescription, int totalTickets, int totalStoryPoints) {
        String systemPrompt = promptBuilder.buildAdrGeneratorSystemPrompt();
        String cacheableContent = promptBuilder.buildAdrGeneratorStaticContent(
                confirmedBacklogJson, projectName, projectDescription, totalTickets, totalStoryPoints);

        return callAgent(systemPrompt, cacheableContent, null);
    }

    public AdrAgentResult revise(String confirmedBacklogJson, String projectName,
                                  String projectDescription, int totalTickets, int totalStoryPoints,
                                  String previousOutput, String feedback) {
        String systemPrompt = promptBuilder.buildAdrGeneratorSystemPrompt();
        String cacheableContent = promptBuilder.buildAdrGeneratorStaticContent(
                confirmedBacklogJson, projectName, projectDescription, totalTickets, totalStoryPoints);
        String dynamicContent = promptBuilder.buildAdrGeneratorRevisionContent(previousOutput, feedback);

        return callAgent(systemPrompt, cacheableContent, dynamicContent);
    }

    private static final int INITIAL_MAX_TOKENS = 16384;
    private static final int MAX_TOKEN_LIMIT = 65536;
    private static final int MAX_TRUNCATION_RETRIES = 2;

    private AdrAgentResult callAgent(String systemPrompt, String cacheableContent, String dynamicContent) {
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
                        "The backlog is too large for ADR generation in a single pass. Try simplifying the project scope.");
            }

            String content = response.content().trim();
            content = stripCodeFences(content);

            try {
                JsonNode parsed = objectMapper.readTree(content);
                return new AdrAgentResult(content, parsed, response.inputTokens(), response.outputTokens(),
                        response.cacheCreationInputTokens(), response.cacheReadInputTokens());
            } catch (Exception e) {
                log.error("Failed to parse ADR agent response (length={}): {}", content.length(), content);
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

    public record AdrAgentResult(
            String rawJson,
            JsonNode parsed,
            int inputTokens,
            int outputTokens,
            int cacheCreationInputTokens,
            int cacheReadInputTokens
    ) {}
}
