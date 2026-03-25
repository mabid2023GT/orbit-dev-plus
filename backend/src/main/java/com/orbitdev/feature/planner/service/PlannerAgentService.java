package com.orbitdev.feature.planner.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orbitdev.feature.planner.dto.CrossEpicDependencyResult;
import com.orbitdev.feature.planner.dto.EnrichedTicketDto;
import com.orbitdev.feature.planner.dto.EpicEnrichmentResult;
import com.orbitdev.shared.agent.AgentPromptBuilder;
import com.orbitdev.shared.agent.AgentResponse;
import com.orbitdev.shared.agent.ClaudeApiClient;
import com.orbitdev.shared.exception.ClaudeApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class PlannerAgentService {

    private static final Logger log = LoggerFactory.getLogger(PlannerAgentService.class);

    private static final int INITIAL_MAX_TOKENS = 16384;
    private static final int MAX_TOKEN_LIMIT = 65536;
    private static final int MAX_TRUNCATION_RETRIES = 2;

    private final ClaudeApiClient claudeApiClient;
    private final AgentPromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;

    public PlannerAgentService(ClaudeApiClient claudeApiClient, AgentPromptBuilder promptBuilder,
                                ObjectMapper objectMapper) {
        this.claudeApiClient = claudeApiClient;
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    // ── Stage A: Epic Enrichment ──

    /**
     * Enriches one epic's tickets with architecture context from ADRs.
     * Cached content: full requirements + full ADRs (charged at 10% after first call).
     * Dynamic content: one epic with all its stories and tasks.
     */
    public EpicEnrichmentAgentResult enrichEpic(String formattedRequirements, String confirmedAdrsJson,
                                                  String epicTitle, String epicDisplayId, String ticketsJson) {
        String systemPrompt = promptBuilder.buildEpicEnrichmentSystemPrompt();
        String cacheableContent = promptBuilder.buildEpicEnrichmentStaticContent(
                formattedRequirements, confirmedAdrsJson);
        String dynamicContent = promptBuilder.buildEpicEnrichmentDynamicContent(
                epicTitle, epicDisplayId, ticketsJson);

        PlannerAgentResult result = callAgent(systemPrompt, cacheableContent, dynamicContent,
                "epic enrichment for " + epicDisplayId);

        return parseEpicEnrichmentResult(result);
    }

    /**
     * Revises a specific epic's enrichment based on user feedback.
     * Previous enrichment output + feedback as dynamic content.
     */
    public EpicEnrichmentAgentResult reviseEpicEnrichment(String formattedRequirements, String confirmedAdrsJson,
                                                            String epicTitle, String epicDisplayId,
                                                            String ticketsJson, String previousEnrichment,
                                                            String feedback) {
        String systemPrompt = promptBuilder.buildEpicEnrichmentSystemPrompt();
        String cacheableContent = promptBuilder.buildEpicEnrichmentStaticContent(
                formattedRequirements, confirmedAdrsJson);
        String dynamicContent = promptBuilder.buildEpicEnrichmentRevisionContent(
                epicTitle, epicDisplayId, ticketsJson, previousEnrichment, feedback);

        PlannerAgentResult result = callAgent(systemPrompt, cacheableContent, dynamicContent,
                "epic enrichment revision for " + epicDisplayId);

        return parseEpicEnrichmentResult(result);
    }

    // ── Stage B: Cross-Epic Dependency Resolution ──

    /**
     * Resolves dependencies between tickets in different epics.
     * Cached content: full requirements + full ADRs.
     * Dynamic content: condensed summaries of all enriched tickets.
     */
    public CrossEpicDependencyAgentResult resolveCrossEpicDependencies(String formattedRequirements,
                                                                         String confirmedAdrsJson,
                                                                         String enrichedTicketSummaries) {
        String systemPrompt = promptBuilder.buildCrossEpicDependencySystemPrompt();
        String cacheableContent = promptBuilder.buildCrossEpicDependencyStaticContent(
                formattedRequirements, confirmedAdrsJson);
        String dynamicContent = promptBuilder.buildCrossEpicDependencyDynamicContent(enrichedTicketSummaries);

        PlannerAgentResult result = callAgent(systemPrompt, cacheableContent, dynamicContent,
                "cross-epic dependency resolution");

        return parseCrossEpicDependencyResult(result);
    }

    // ── Shared Call Infrastructure ──

    private PlannerAgentResult callAgent(String systemPrompt, String cacheableContent,
                                          String dynamicContent, String operationName) {
        int maxTokens = INITIAL_MAX_TOKENS;

        for (int attempt = 0; attempt <= MAX_TRUNCATION_RETRIES; attempt++) {
            AgentResponse response = claudeApiClient.sendMessageWithCaching(
                    systemPrompt, cacheableContent, dynamicContent, maxTokens);

            if (response.wasTruncated() && attempt < MAX_TRUNCATION_RETRIES) {
                maxTokens = Math.min(maxTokens * 2, MAX_TOKEN_LIMIT);
                log.warn("[{}] Claude response truncated (used {} output tokens). Retrying with maxTokens={}",
                        operationName, response.outputTokens(), maxTokens);
                continue;
            }

            if (response.wasTruncated()) {
                log.error("[{}] Claude response still truncated after {} retries at maxTokens={}",
                        operationName, MAX_TRUNCATION_RETRIES, maxTokens);
                throw ClaudeApiException.invalidResponse(
                        "Response too large for " + operationName + ". Try simplifying the project scope.");
            }

            String content = response.content().trim();
            content = stripCodeFences(content);

            try {
                JsonNode parsed = objectMapper.readTree(content);
                return new PlannerAgentResult(content, parsed, response.inputTokens(), response.outputTokens(),
                        response.cacheCreationInputTokens(), response.cacheReadInputTokens());
            } catch (Exception e) {
                log.error("[{}] Failed to parse agent response (length={}): {}",
                        operationName, content.length(), content);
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

    // ── Result Parsing ──

    private EpicEnrichmentAgentResult parseEpicEnrichmentResult(PlannerAgentResult result) {
        JsonNode root = result.parsed();

        List<EnrichedTicketDto> enrichedTickets = new ArrayList<>();
        JsonNode ticketsNode = root.path("enrichedTickets");
        if (ticketsNode.isArray()) {
            for (JsonNode t : ticketsNode) {
                List<String> depsWithinEpic = new ArrayList<>();
                JsonNode depsNode = t.path("dependsOnWithinEpic");
                if (depsNode.isArray()) {
                    for (JsonNode d : depsNode) {
                        depsWithinEpic.add(d.asText());
                    }
                }
                enrichedTickets.add(new EnrichedTicketDto(
                        t.path("displayId").asText(),
                        t.path("updatedDescription").asText(),
                        t.path("architectureNotes").asText(""),
                        depsWithinEpic
                ));
            }
        }

        List<EpicEnrichmentResult.DependencyEdgeDto> withinEpicDeps = new ArrayList<>();
        JsonNode depsNode = root.path("withinEpicDependencies");
        if (depsNode.isArray()) {
            for (JsonNode d : depsNode) {
                withinEpicDeps.add(new EpicEnrichmentResult.DependencyEdgeDto(
                        d.path("from").asText(),
                        d.path("to").asText(),
                        d.path("reason").asText("")
                ));
            }
        }

        List<EpicEnrichmentResult.SuggestedTicketDto> suggestedTickets = new ArrayList<>();
        JsonNode suggestedNode = root.path("suggestedNewTickets");
        if (suggestedNode.isArray()) {
            for (JsonNode s : suggestedNode) {
                suggestedTickets.add(new EpicEnrichmentResult.SuggestedTicketDto(
                        s.path("title").asText(),
                        s.path("description").asText(),
                        s.path("type").asText("TASK"),
                        s.path("storyPoints").asInt(1),
                        s.path("parentDisplayId").asText("")
                ));
            }
        }

        EpicEnrichmentResult enrichmentResult = new EpicEnrichmentResult(
                enrichedTickets, withinEpicDeps, suggestedTickets);

        return new EpicEnrichmentAgentResult(enrichmentResult, result.rawJson(),
                result.inputTokens(), result.outputTokens(),
                result.cacheCreationInputTokens(), result.cacheReadInputTokens());
    }

    private CrossEpicDependencyAgentResult parseCrossEpicDependencyResult(PlannerAgentResult result) {
        JsonNode root = result.parsed();

        List<CrossEpicDependencyResult.DependencyEdgeDto> crossEpicDeps = new ArrayList<>();
        JsonNode depsNode = root.path("crossEpicDependencies");
        if (depsNode.isArray()) {
            for (JsonNode d : depsNode) {
                crossEpicDeps.add(new CrossEpicDependencyResult.DependencyEdgeDto(
                        d.path("from").asText(),
                        d.path("to").asText(),
                        d.path("reason").asText("")
                ));
            }
        }

        CrossEpicDependencyResult dependencyResult = new CrossEpicDependencyResult(crossEpicDeps);

        return new CrossEpicDependencyAgentResult(dependencyResult, result.rawJson(),
                result.inputTokens(), result.outputTokens(),
                result.cacheCreationInputTokens(), result.cacheReadInputTokens());
    }

    // ── Result Records ──

    public record PlannerAgentResult(
            String rawJson,
            JsonNode parsed,
            int inputTokens,
            int outputTokens,
            int cacheCreationInputTokens,
            int cacheReadInputTokens
    ) {}

    public record EpicEnrichmentAgentResult(
            EpicEnrichmentResult enrichment,
            String rawJson,
            int inputTokens,
            int outputTokens,
            int cacheCreationInputTokens,
            int cacheReadInputTokens
    ) {}

    public record CrossEpicDependencyAgentResult(
            CrossEpicDependencyResult dependencies,
            String rawJson,
            int inputTokens,
            int outputTokens,
            int cacheCreationInputTokens,
            int cacheReadInputTokens
    ) {}
}
