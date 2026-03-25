package com.orbitdev.shared.agent;

import com.orbitdev.shared.requirements.model.ProjectRequirement;
import com.orbitdev.shared.requirements.model.RequirementCategory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class AgentPromptBuilder {

    public String buildSprintPlannerSystemPrompt() {
        return """
                You are a senior engineering project manager. Your job is to analyze a product description and decompose it into a structured engineering backlog.

                Rules:
                - Break the product into Epics (large feature areas)
                - Each Epic contains Stories (user-facing deliverables)
                - Each Story contains Tasks (atomic engineering work items)
                - Assign story point estimates to every Epic, Story, and Task using only these values: 1, 2, 3, 5, 8, 13
                - Epic storyPoints should equal the sum of its stories' storyPoints
                - For every Task, estimate two time durations:
                  - "humanDevHours": how many hours a mid-level developer would take to complete this task manually
                  - "vibeCodingHours": how many hours the same task would take using AI-assisted vibe coding (Claude Code, Copilot, Cursor, etc.)
                  - Use realistic estimates. Vibe coding is typically 2-5x faster for boilerplate, CRUD, and well-defined tasks, but only 1.2-1.5x faster for complex architecture, debugging, and novel algorithms.
                - Story humanDevHours = sum of its tasks' humanDevHours. Same for vibeCodingHours.
                - Epic humanDevHours = sum of its stories' humanDevHours. Same for vibeCodingHours.
                - Flag risks, unknowns, and potential blockers
                - Be thorough — cover the full scope of the product, not just the obvious features
                - Include infrastructure, testing, and deployment tasks — not just feature code
                - Every task should be small enough for a single developer to complete in 1-3 days

                Output format: Return a JSON object matching this schema exactly. Do not include any text outside the JSON.

                {
                  "epics": [
                    {
                      "title": "string",
                      "description": "string",
                      "storyPoints": 0,
                      "humanDevHours": 0,
                      "vibeCodingHours": 0,
                      "stories": [
                        {
                          "title": "string",
                          "description": "string",
                          "storyPoints": 0,
                          "humanDevHours": 0,
                          "vibeCodingHours": 0,
                          "tasks": [
                            {
                              "title": "string",
                              "description": "string",
                              "storyPoints": 0,
                              "humanDevHours": 0,
                              "vibeCodingHours": 0
                            }
                          ]
                        }
                      ]
                    }
                  ],
                  "risks": ["string"],
                  "totalStoryPoints": 0,
                  "totalTickets": 0,
                  "totalHumanDevHours": 0,
                  "totalVibeCodingHours": 0
                }""";
    }

    /**
     * Static content for the Sprint Planner — cached across calls.
     * Formats structured requirements by category. Much smaller and more structured
     * than raw file text — typically 80-90% fewer tokens.
     */
    public String buildSprintPlannerStaticContent(List<ProjectRequirement> requirements,
                                                   int versionNumber, String projectDescription) {
        StringBuilder content = new StringBuilder();

        if (projectDescription != null && !projectDescription.isBlank()) {
            content.append("Project Description:\n");
            content.append(projectDescription);
            content.append("\n\n");
        }

        content.append("Structured Requirements (Version ").append(versionNumber);
        content.append(", ").append(requirements.size()).append(" requirements):\n\n");

        // Group by category, preserving enum order
        Map<RequirementCategory, List<ProjectRequirement>> byCategory = requirements.stream()
                .collect(Collectors.groupingBy(ProjectRequirement::getCategory,
                        LinkedHashMap::new, Collectors.toList()));

        for (Map.Entry<RequirementCategory, List<ProjectRequirement>> entry : byCategory.entrySet()) {
            List<ProjectRequirement> catReqs = entry.getValue();
            content.append("### ").append(entry.getKey().name())
                    .append(" (").append(catReqs.size()).append(" requirements)\n");

            int num = 1;
            for (ProjectRequirement req : catReqs) {
                content.append(num++).append(". [").append(req.getPriority().name()).append("] ");
                content.append(req.getTitle()).append(" — ").append(req.getDescription()).append("\n");
            }
            content.append("\n");
        }

        return content.toString();
    }

    /**
     * Dynamic content for Sprint Planner revisions — NOT cached.
     * Contains the previous output and user feedback, which change every revision.
     */
    public String buildSprintPlannerRevisionContent(String previousOutput, String feedback) {
        StringBuilder content = new StringBuilder();

        content.append("Previous backlog was reviewed. User feedback:\n\"");
        content.append(feedback);
        content.append("\"\n\n");
        content.append("Previous backlog for reference:\n");
        content.append(previousOutput);
        content.append("\n\n");
        content.append("Revise the backlog based on the feedback. Keep unchanged items as-is. Only modify, add, or remove items based on the feedback.\n");

        return content.toString();
    }

    // ── Requirements Extraction Prompts ──

    public String buildRequirementExtractionSystemPrompt() {
        return """
                You are a requirements extraction specialist. Your job is to read a section of product documentation and extract every product requirement, feature request, constraint, and specification mentioned in it.

                Rules:
                - Extract ALL requirements — functional, non-functional, technical constraints, integrations, business rules, and UX requirements
                - Categorize each requirement: FUNCTIONAL, NON_FUNCTIONAL, TECHNICAL_CONSTRAINT, INTEGRATION, BUSINESS_RULE, USER_EXPERIENCE
                - Assign priority: HIGH (core/critical), MEDIUM (important but not blocking), LOW (nice-to-have)
                - Include a source reference (section name, paragraph, or page reference) for traceability
                - Be thorough — if something sounds like a requirement, extract it. False positives are better than missed requirements.
                - Do not invent requirements — only extract what is explicitly or strongly implied in the text
                - If the same requirement appears multiple times, extract it once with the most detailed description

                Output format: Return a JSON object matching the schema exactly. Do not include any text outside the JSON.

                {
                  "requirements": [
                    {
                      "category": "FUNCTIONAL",
                      "title": "string",
                      "description": "string",
                      "priority": "HIGH",
                      "sourceReference": "string"
                    }
                  ]
                }""";
    }

    public String buildRequirementExtractionChunkContent(String chunkText, int chunkIndex, int totalChunks, String projectName) {
        return "This is section " + chunkIndex + " of " + totalChunks +
                " from the product documentation for \"" + projectName + "\".\n\n" +
                "--- Document Content ---\n" +
                chunkText + "\n" +
                "--- End of Content ---\n\n" +
                "Extract all product requirements from this section.";
    }

    public String buildRequirementMergeSystemPrompt() {
        return """
                You are a requirements analyst. You have received requirement extractions from multiple sections of a product document. Your job is to merge them into a single, clean, deduplicated set of requirements.

                Rules:
                - Remove exact duplicates (same requirement extracted from overlapping chunks)
                - Merge near-duplicates — keep the most detailed version
                - Resolve conflicts — if two extractions contradict, keep the more specific one and note the conflict
                - Ensure consistent categorization — if the same requirement was categorized differently in different chunks, pick the most accurate category
                - Re-assign priorities based on the full picture (a requirement mentioned 5 times is likely HIGH)
                - Maintain source references from the original extractions
                - Number requirements sequentially within each category

                Output format: Return a JSON object matching the schema exactly. Do not include any text outside the JSON.

                {
                  "requirements": [
                    {
                      "category": "FUNCTIONAL",
                      "title": "string",
                      "description": "string",
                      "priority": "HIGH | MEDIUM | LOW",
                      "sourceReference": "string"
                    }
                  ],
                  "mergeNotes": "string"
                }""";
    }

    public String buildRequirementMergeContent(String extractionsJson, String projectName, String projectDescription) {
        StringBuilder content = new StringBuilder();
        content.append("Project: ").append(projectName).append("\n");
        content.append("Description: ").append(projectDescription != null ? projectDescription : "(none)").append("\n\n");
        content.append("Below are the requirement extractions to merge into a single unified set.\n\n");
        content.append(extractionsJson);
        return content.toString();
    }

    public String buildRequirementVerificationSystemPrompt() {
        return """
                You are a QA analyst verifying requirements completeness. You have a set of extracted requirements and a list of topics from the source documents. Your job is to identify any topics that are NOT covered by the extracted requirements.

                Rules:
                - Compare each source topic against the requirements list
                - A topic is "covered" if at least one requirement addresses it (exact match not needed — semantic coverage counts)
                - Flag any topic that has NO matching requirement as a gap
                - Be conservative — if in doubt, flag it as a gap (better to flag too many than miss one)
                - Calculate coverage percentage: coveredTopics / totalTopics * 100
                - For each gap, suggest what requirement might be missing

                Output format: Return a JSON object matching the schema exactly. Do not include any text outside the JSON.

                {
                  "totalTopics": 0,
                  "coveredTopics": 0,
                  "coveragePercentage": 0,
                  "gaps": ["string"]
                }""";
    }

    public String buildRequirementVerificationContent(String requirementsJson, String fileSummaries) {
        return "Extracted Requirements:\n" + requirementsJson + "\n\n" +
                "Source Document Topics (section headings and key subjects):\n" + fileSummaries + "\n\n" +
                "Compare the requirements against the source topics and identify any gaps.";
    }

    public String buildRequirementRevisionSystemPrompt() {
        return """
                You are a requirements analyst updating a confirmed set of requirements based on user feedback. Your job is to apply the requested changes while preserving everything that was not mentioned in the feedback.

                Rules:
                - Read the feedback carefully — only change what is explicitly requested
                - For each requirement in the output, mark its changeType:
                  - UNCHANGED — not affected by the feedback
                  - ADDED — new requirement created from the feedback
                  - MODIFIED — existing requirement updated based on the feedback
                  - REMOVED — requirement explicitly dropped by the feedback (keep it in the list with changeType=REMOVED for tracking)
                - Do NOT remove requirements unless the feedback explicitly asks for removal
                - Do NOT modify requirements unless the feedback specifically mentions them
                - Maintain all categories, priorities, and source references for unchanged items
                - New requirements should have appropriate categories and priorities

                Output format: Return a JSON object matching the schema exactly. Do not include any text outside the JSON.

                {
                  "requirements": [
                    {
                      "category": "FUNCTIONAL",
                      "title": "string",
                      "description": "string",
                      "priority": "HIGH | MEDIUM | LOW",
                      "sourceReference": "string",
                      "changeType": "UNCHANGED | ADDED | MODIFIED | REMOVED"
                    }
                  ],
                  "changeSummary": "string"
                }""";
    }

    public String buildRequirementRevisionStaticContent(String currentRequirementsJson) {
        return "Current Requirements:\n" + currentRequirementsJson;
    }

    public String buildRequirementRevisionDynamicContent(String userFeedback) {
        return "User Feedback:\n\"" + userFeedback + "\"\n\n" +
                "Apply the feedback and return the full updated requirement set with change markers.";
    }

    // ── ADR & Planner Prompts ──

    public String buildAdrGeneratorSystemPrompt() {
        return """
                You are a senior software architect. Your job is to analyze an engineering backlog and identify all significant architecture decisions that need to be made before development begins.

                Rules:
                - Identify technology decisions that affect the system's structure, scalability, or maintainability
                - For each decision, generate 2-4 viable options with detailed pros and cons
                - Weigh tradeoffs against the project's scope, scale, and constraints
                - Provide a clear recommendation with justified reasoning for each decision
                - Consider: databases, API design, authentication, messaging, caching, deployment, testing strategy, third-party integrations
                - Do not recommend over-engineered solutions for simple projects
                - Ground every decision in the actual tickets — reference specific epics or stories when relevant
                - Output formal ADR format

                Output format: Return a JSON object matching the schema exactly. Do not include any text outside the JSON.

                {
                  "adrs": [
                    {
                      "title": "string",
                      "context": "string — why this decision is needed",
                      "options": [
                        {
                          "name": "string",
                          "pros": ["string"],
                          "cons": ["string"],
                          "recommended": false
                        }
                      ],
                      "recommendation": "string — name of recommended option",
                      "reasoning": "string — detailed justification"
                    }
                  ],
                  "ticketUpdates": [
                    {
                      "ticketDisplayId": "DEV-3",
                      "addToDescription": "string — architecture context to append"
                    }
                  ],
                  "newTickets": [
                    {
                      "title": "string",
                      "description": "string",
                      "type": "TASK",
                      "storyPoints": 0,
                      "parentDisplayId": "DEV-1"
                    }
                  ]
                }""";
    }

    /**
     * Static content for the ADR Generator — cached across calls.
     * Contains the confirmed backlog (epics/stories/tasks) and project metadata.
     */
    public String buildAdrGeneratorStaticContent(String confirmedBacklogJson, String projectName,
                                                   String projectDescription, int totalTickets,
                                                   int totalStoryPoints) {
        StringBuilder content = new StringBuilder();
        content.append("Project: ").append(projectName).append("\n");
        if (projectDescription != null && !projectDescription.isBlank()) {
            content.append("Description: ").append(projectDescription).append("\n");
        }
        content.append("Total Tickets: ").append(totalTickets).append("\n");
        content.append("Total Story Points: ").append(totalStoryPoints).append("\n\n");
        content.append("Confirmed Backlog:\n");
        content.append(confirmedBacklogJson);
        return content.toString();
    }

    /**
     * Dynamic content for ADR Generator revisions — NOT cached.
     * Contains the previous ADR output and user feedback.
     */
    public String buildAdrGeneratorRevisionContent(String previousOutput, String feedback) {
        StringBuilder content = new StringBuilder();
        content.append("Previous ADRs were reviewed. User feedback:\n\"");
        content.append(feedback);
        content.append("\"\n\n");
        content.append("Previous ADRs for reference:\n");
        content.append(previousOutput);
        content.append("\n\n");
        content.append("Revise the ADRs based on the feedback. Keep unchanged decisions as-is.\n");
        return content.toString();
    }

    public String buildPreDevPlannerSystemPrompt() {
        return """
                You are a senior tech lead planning the development execution order for a project. Your job is to analyze all tickets and architecture decisions, then produce a strictly sequential execution queue with a dependency graph.

                Rules:
                - Read every ticket (epics, stories, tasks) and every ADR
                - Determine which tickets must be completed before others based on:
                  - Code dependencies (e.g., database schema before models, models before API endpoints)
                  - Architecture constraints from ADRs
                  - Logical ordering (infrastructure before features, backend before frontend for shared APIs)
                - Produce a single, strictly sequential queue — one ticket at a time, no parallelism
                - Identify the critical path — the longest chain of dependent tickets
                - Flag any tickets that could be safely reordered without breaking dependencies
                - Every ticket must appear exactly once in the queue
                - Provide rationale for each ticket's position
                - Only include TASK-level tickets in the queue — Epics and Stories are organizational, not executable

                Output format: Return a JSON object matching the schema exactly. Do not include any text outside the JSON.""";
    }

    // ── Pre-Dev Planner — Stage A: Epic Enrichment Prompts ──

    public String buildEpicEnrichmentSystemPrompt() {
        return """
                You are a senior software architect and tech lead. You have full knowledge of the project requirements \
                and confirmed architecture decisions (ADRs). Your job is to analyze one epic and its tickets, then:

                1. ENRICH each ticket's description with specific architecture context from the ADRs:
                   - Which technology/framework applies (from ADR decisions)
                   - Which patterns and conventions to follow
                   - What specific implementation approach to use
                   - What integration points exist with other system components
                   - Any constraints or edge cases from the architecture decisions

                2. IDENTIFY dependencies between tickets WITHIN this epic:
                   - Which ticket must be completed before which
                   - Based on: code dependencies, data model dependencies, API contract dependencies
                   - Do NOT identify cross-epic dependencies — that is handled separately

                3. SUGGEST any missing tickets this epic needs:
                   - Infrastructure setup, configuration, migration scripts
                   - Only suggest tickets that clearly belong to THIS epic

                Rules:
                - Read every ticket carefully — do not skip any
                - Every ticket in the epic must appear in your output (even if unchanged)
                - Architecture context must be specific and actionable — not generic advice
                - Reference specific ADR decisions by title when relevant
                - Dependency edges must use ticket display IDs (DEV-{number})
                - Do not change ticket titles — only enrich descriptions

                Output format: Return a JSON object matching this schema exactly. Do not include any text outside the JSON.

                {
                  "enrichedTickets": [
                    {
                      "displayId": "DEV-1",
                      "updatedDescription": "string — original description + architecture context appended",
                      "architectureNotes": "string — summary of which ADR decisions apply and why",
                      "dependsOnWithinEpic": ["DEV-2"]
                    }
                  ],
                  "withinEpicDependencies": [
                    {
                      "from": "DEV-2",
                      "to": "DEV-1",
                      "reason": "string — why this dependency exists"
                    }
                  ],
                  "suggestedNewTickets": [
                    {
                      "title": "string",
                      "description": "string",
                      "type": "TASK",
                      "storyPoints": 0,
                      "parentDisplayId": "DEV-1"
                    }
                  ]
                }""";
    }

    /**
     * Static content for epic enrichment — cached across all epic calls.
     * Contains full structured requirements + full ADR results.
     * Typically ~15-25K tokens, charged at 10% after first call.
     */
    public String buildEpicEnrichmentStaticContent(String formattedRequirements, String confirmedAdrsJson) {
        StringBuilder content = new StringBuilder();
        content.append("=== PROJECT REQUIREMENTS ===\n\n");
        content.append(formattedRequirements);
        content.append("\n\n=== CONFIRMED ARCHITECTURE DECISIONS (ADRs) ===\n\n");
        content.append(confirmedAdrsJson);
        return content.toString();
    }

    /**
     * Dynamic content for epic enrichment — changes per epic, NOT cached.
     * Contains one epic with all its stories and tasks (full details).
     * Typically ~2-5K tokens per epic.
     */
    public String buildEpicEnrichmentDynamicContent(String epicTitle, String epicDisplayId, String ticketsJson) {
        StringBuilder content = new StringBuilder();
        content.append("=== EPIC TO ANALYZE ===\n\n");
        content.append("Epic: ").append(epicDisplayId).append(" — ").append(epicTitle).append("\n\n");
        content.append("Tickets in this epic (stories and tasks with full details):\n");
        content.append(ticketsJson);
        content.append("\n\nEnrich every ticket above with architecture context from the ADRs. ");
        content.append("Identify within-epic dependencies. Suggest any missing tickets.");
        return content.toString();
    }

    /**
     * Dynamic content for revising a specific epic's enrichment based on user feedback.
     */
    public String buildEpicEnrichmentRevisionContent(String epicTitle, String epicDisplayId,
                                                       String ticketsJson, String previousEnrichment,
                                                       String feedback) {
        StringBuilder content = new StringBuilder();
        content.append("=== EPIC TO RE-ANALYZE ===\n\n");
        content.append("Epic: ").append(epicDisplayId).append(" — ").append(epicTitle).append("\n\n");
        content.append("Tickets in this epic:\n");
        content.append(ticketsJson);
        content.append("\n\n=== PREVIOUS ENRICHMENT OUTPUT ===\n\n");
        content.append(previousEnrichment);
        content.append("\n\n=== USER FEEDBACK ===\n\n\"");
        content.append(feedback);
        content.append("\"\n\nRevise the enrichment based on the feedback. Keep unchanged items as-is.");
        return content.toString();
    }

    // ── Pre-Dev Planner — Stage B: Cross-Epic Dependency Prompts ──

    public String buildCrossEpicDependencySystemPrompt() {
        return """
                You are a senior tech lead analyzing cross-epic dependencies for a software project. \
                You have the full project requirements and architecture decisions. You are given a condensed \
                summary of all tickets (already enriched with architecture context, with within-epic dependencies \
                already resolved).

                Your ONLY job is to identify dependencies BETWEEN epics — tickets in different epics that \
                depend on each other. Do NOT repeat within-epic dependencies (those are already resolved).

                Focus on:
                - Shared database schemas (one epic creates tables another epic reads)
                - API contracts (one epic builds endpoints another epic consumes)
                - Shared libraries/utilities (one epic creates shared code another epic uses)
                - Infrastructure ordering (deployment/config epic before feature epics)
                - Authentication/authorization (auth epic before any protected feature epic)

                Rules:
                - Only output edges where the two tickets are in DIFFERENT epics
                - Use ticket display IDs (DEV-{number})
                - Every edge must have a brief reason
                - If there are no cross-epic dependencies, return an empty list

                Output format: Return a JSON object matching this schema exactly. Do not include any text outside the JSON.

                {
                  "crossEpicDependencies": [
                    {
                      "from": "DEV-15",
                      "to": "DEV-3",
                      "reason": "string — why this cross-epic dependency exists"
                    }
                  ]
                }""";
    }

    /**
     * Static content for cross-epic dependency resolution — cached.
     * Same requirements + ADRs as Stage A.
     */
    public String buildCrossEpicDependencyStaticContent(String formattedRequirements, String confirmedAdrsJson) {
        return buildEpicEnrichmentStaticContent(formattedRequirements, confirmedAdrsJson);
    }

    /**
     * Dynamic content for cross-epic dependency resolution — NOT cached.
     * Contains condensed summaries of all enriched tickets across all epics.
     */
    public String buildCrossEpicDependencyDynamicContent(String enrichedTicketSummaries) {
        StringBuilder content = new StringBuilder();
        content.append("=== ALL ENRICHED TICKETS (condensed summaries) ===\n\n");
        content.append("Format: DISPLAY_ID | TYPE | EPIC | \"TITLE\" | arch: KEY_DECISIONS | within-epic deps: [DEPS]\n\n");
        content.append(enrichedTicketSummaries);
        content.append("\n\nIdentify dependencies BETWEEN epics only. Do NOT repeat within-epic dependencies.");
        return content.toString();
    }
}
