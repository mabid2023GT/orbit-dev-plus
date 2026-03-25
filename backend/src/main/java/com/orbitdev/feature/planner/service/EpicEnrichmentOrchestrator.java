package com.orbitdev.feature.planner.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orbitdev.feature.adr.model.AdrOption;
import com.orbitdev.feature.adr.model.ArchitectureDecisionRecord;
import com.orbitdev.feature.adr.repository.AdrOptionRepository;
import com.orbitdev.feature.adr.repository.AdrRepository;
import com.orbitdev.feature.planner.dto.CrossEpicDependencyResult;
import com.orbitdev.feature.planner.dto.EnrichedTicketDto;
import com.orbitdev.feature.planner.dto.EpicEnrichmentResult;
import com.orbitdev.feature.sprint.model.Epic;
import com.orbitdev.feature.sprint.model.SprintPlan;
import com.orbitdev.feature.sprint.model.Story;
import com.orbitdev.feature.sprint.model.Task;
import com.orbitdev.feature.sprint.repository.EpicRepository;
import com.orbitdev.feature.sprint.repository.SprintPlanRepository;
import com.orbitdev.feature.sprint.repository.StoryRepository;
import com.orbitdev.feature.sprint.repository.TaskRepository;
import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.requirements.model.ProjectRequirement;
import com.orbitdev.shared.requirements.model.RequirementVersionStatus;
import com.orbitdev.shared.requirements.repository.ProjectRequirementRepository;
import com.orbitdev.shared.requirements.repository.RequirementVersionRepository;
import com.orbitdev.shared.ticket.model.Ticket;
import com.orbitdev.shared.ticket.model.TicketType;
import com.orbitdev.shared.ticket.repository.TicketRepository;
import com.orbitdev.shared.ticket.service.TicketService;
import com.orbitdev.shared.agent.AgentPromptBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class EpicEnrichmentOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(EpicEnrichmentOrchestrator.class);

    private final PlannerAgentService plannerAgentService;
    private final AgentPromptBuilder promptBuilder;
    private final SprintPlanRepository sprintPlanRepository;
    private final EpicRepository epicRepository;
    private final StoryRepository storyRepository;
    private final TaskRepository taskRepository;
    private final TicketRepository ticketRepository;
    private final TicketService ticketService;
    private final AdrRepository adrRepository;
    private final AdrOptionRepository adrOptionRepository;
    private final RequirementVersionRepository requirementVersionRepository;
    private final ProjectRequirementRepository projectRequirementRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTx;

    private final ConcurrentHashMap<UUID, String> enrichmentErrors = new ConcurrentHashMap<>();

    public EpicEnrichmentOrchestrator(PlannerAgentService plannerAgentService,
                                       AgentPromptBuilder promptBuilder,
                                       SprintPlanRepository sprintPlanRepository,
                                       EpicRepository epicRepository,
                                       StoryRepository storyRepository,
                                       TaskRepository taskRepository,
                                       TicketRepository ticketRepository,
                                       TicketService ticketService,
                                       AdrRepository adrRepository,
                                       AdrOptionRepository adrOptionRepository,
                                       RequirementVersionRepository requirementVersionRepository,
                                       ProjectRequirementRepository projectRequirementRepository,
                                       ObjectMapper objectMapper,
                                       PlatformTransactionManager txManager) {
        this.plannerAgentService = plannerAgentService;
        this.promptBuilder = promptBuilder;
        this.sprintPlanRepository = sprintPlanRepository;
        this.epicRepository = epicRepository;
        this.storyRepository = storyRepository;
        this.taskRepository = taskRepository;
        this.ticketRepository = ticketRepository;
        this.ticketService = ticketService;
        this.adrRepository = adrRepository;
        this.adrOptionRepository = adrOptionRepository;
        this.requirementVersionRepository = requirementVersionRepository;
        this.projectRequirementRepository = projectRequirementRepository;
        this.objectMapper = objectMapper;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Runs the full enrichment pipeline: Stage A (per-epic) + Stage B (cross-epic).
     * Each epic result is persisted immediately after completion — fully resumable.
     * Returns the raw JSON of cross-epic dependencies (Stage B output).
     */
    public EnrichmentOutput runEnrichment(UUID projectId) {
        enrichmentErrors.remove(projectId);

        try {
            // Load cached content (requirements + ADRs) — shared across all epic calls
            String formattedRequirements = loadFormattedRequirements(projectId);
            String confirmedAdrsJson = loadConfirmedAdrsJson(projectId);

            // Load epics in display order
            SprintPlan sprintPlan = sprintPlanRepository.findByProjectId(projectId)
                    .orElseThrow(() -> new ConflictException("PHASE_NOT_READY",
                            "Sprint plan not confirmed. Complete Phase 1 first."));
            List<Epic> epics = epicRepository.findBySprintPlanIdOrderByDisplayOrderAsc(sprintPlan.getId());

            if (epics.isEmpty()) {
                throw new ConflictException("PHASE_NOT_READY", "No epics found. Complete Phase 1 first.");
            }

            // ── Stage A: Epic-by-epic enrichment ──
            // Each epic is committed in its own REQUIRES_NEW transaction so the
            // progress polling endpoint can see intermediate completions in real-time.
            for (Epic epic : epics) {
                if ("COMPLETED".equals(epic.getEnrichmentStatus())) {
                    log.info("Skipping already-enriched epic: {} (display_order={})", epic.getId(), epic.getDisplayOrder());
                    continue;
                }

                requiresNewTx.executeWithoutResult(status ->
                        enrichSingleEpic(projectId, epic, formattedRequirements, confirmedAdrsJson));
            }

            // ── Stage B: Cross-epic dependency resolution ──
            String enrichedTicketSummaries = buildEnrichedTicketSummaries(projectId, epics);

            PlannerAgentService.CrossEpicDependencyAgentResult crossEpicResult =
                    plannerAgentService.resolveCrossEpicDependencies(
                            formattedRequirements, confirmedAdrsJson, enrichedTicketSummaries);

            // Store cross-epic dependencies in its own transaction
            requiresNewTx.executeWithoutResult(status ->
                    storeCrossEpicDependencies(projectId, crossEpicResult.dependencies()));

            log.info("Enrichment complete for project {}. {} epics enriched. {} cross-epic dependencies.",
                    projectId, epics.size(), crossEpicResult.dependencies().crossEpicDependencies().size());

            return new EnrichmentOutput(
                    epics.size(),
                    crossEpicResult.dependencies(),
                    crossEpicResult.rawJson()
            );
        } catch (Exception e) {
            enrichmentErrors.put(projectId, e.getMessage());
            throw e;
        }
    }

    /**
     * Returns enrichment progress: how many epics are done vs total.
     */
    @Transactional(readOnly = true)
    public EnrichmentProgress getProgress(UUID projectId) {
        // Check for stored error first
        String error = enrichmentErrors.get(projectId);

        SprintPlan sprintPlan = sprintPlanRepository.findByProjectId(projectId).orElse(null);
        if (sprintPlan == null) {
            return new EnrichmentProgress(0, 0, null, error != null ? "FAILED" : "NOT_STARTED", error);
        }

        List<Epic> epics = epicRepository.findBySprintPlanIdOrderByDisplayOrderAsc(sprintPlan.getId());
        int total = epics.size();
        int completed = 0;
        String currentEpicTitle = null;

        for (Epic epic : epics) {
            if ("COMPLETED".equals(epic.getEnrichmentStatus())) {
                completed++;
            } else if (currentEpicTitle == null) {
                // First non-completed epic is the "current" one
                Ticket epicTicket = ticketRepository.findById(epic.getTicketId()).orElse(null);
                if (epicTicket != null) {
                    currentEpicTitle = epicTicket.getTitle();
                }
            }
        }

        if (error != null) {
            return new EnrichmentProgress(completed, total, null, "FAILED", error);
        }

        String status = completed == 0 ? "NOT_STARTED" : completed < total ? "IN_PROGRESS" : "COMPLETED";
        return new EnrichmentProgress(completed, total, currentEpicTitle, status, null);
    }

    /**
     * Resets all epic enrichment statuses to PENDING for re-generation.
     */
    @Transactional
    public void resetEnrichment(UUID projectId) {
        enrichmentErrors.remove(projectId);
        SprintPlan sprintPlan = sprintPlanRepository.findByProjectId(projectId).orElse(null);
        if (sprintPlan == null) return;

        List<Epic> epics = epicRepository.findBySprintPlanIdOrderByDisplayOrderAsc(sprintPlan.getId());
        for (Epic epic : epics) {
            epic.setEnrichmentStatus("PENDING");
            epicRepository.save(epic);
        }
        log.info("Reset enrichment for project {} — {} epics set to PENDING", projectId, epics.size());
    }

    // ── Private: Stage A helpers ──

    private void enrichSingleEpic(UUID projectId, Epic epic, String formattedRequirements, String confirmedAdrsJson) {
        Ticket epicTicket = ticketRepository.findById(epic.getTicketId())
                .orElseThrow(() -> new ConflictException("Ticket not found for epic: " + epic.getId()));

        log.info("Enriching epic: {} — {}", epicTicket.getDisplayId(), epicTicket.getTitle());

        // Build the JSON of all tickets in this epic (stories + tasks)
        String ticketsJson = buildEpicTicketsJson(epic);

        PlannerAgentService.EpicEnrichmentAgentResult result = plannerAgentService.enrichEpic(
                formattedRequirements, confirmedAdrsJson,
                epicTicket.getTitle(), epicTicket.getDisplayId(), ticketsJson);

        // Apply enrichment results to tickets in DB
        applyEnrichmentResults(projectId, result.enrichment());

        // Mark epic as completed
        epic.setEnrichmentStatus("COMPLETED");
        epicRepository.save(epic);

        log.info("Epic enriched: {} — {} tickets updated, {} within-epic deps, {} suggested tickets",
                epicTicket.getDisplayId(),
                result.enrichment().enrichedTickets().size(),
                result.enrichment().withinEpicDependencies().size(),
                result.enrichment().suggestedNewTickets().size());
    }

    private void applyEnrichmentResults(UUID projectId, EpicEnrichmentResult enrichment) {
        // Update ticket descriptions with architecture context
        for (EnrichedTicketDto enrichedTicket : enrichment.enrichedTickets()) {
            ticketRepository.findByProjectIdAndDisplayId(projectId, enrichedTicket.displayId())
                    .ifPresent(ticket -> {
                        if (enrichedTicket.updatedDescription() != null && !enrichedTicket.updatedDescription().isBlank()) {
                            ticket.setDescription(enrichedTicket.updatedDescription());
                            ticketRepository.save(ticket);
                        }
                    });
        }

        // Store within-epic dependencies
        for (EpicEnrichmentResult.DependencyEdgeDto dep : enrichment.withinEpicDependencies()) {
            addDependencyByDisplayId(projectId, dep.from(), dep.to());
        }

        // Create suggested new tickets
        for (EpicEnrichmentResult.SuggestedTicketDto suggested : enrichment.suggestedNewTickets()) {
            if (suggested.title() == null || suggested.title().isBlank()) continue;

            TicketType type;
            try {
                type = TicketType.valueOf(suggested.type());
            } catch (IllegalArgumentException e) {
                type = TicketType.TASK;
            }

            ticketService.createTicket(projectId, suggested.title(), suggested.description(),
                    type, suggested.storyPoints(), suggested.parentDisplayId());
        }
    }

    // ── Private: Stage B helpers ──

    private void storeCrossEpicDependencies(UUID projectId, CrossEpicDependencyResult crossEpicResult) {
        for (CrossEpicDependencyResult.DependencyEdgeDto dep : crossEpicResult.crossEpicDependencies()) {
            addDependencyByDisplayId(projectId, dep.from(), dep.to());
        }
    }

    // ── Private: Data loading ──

    private String loadFormattedRequirements(UUID projectId) {
        var confirmedVersion = requirementVersionRepository
                .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.CONFIRMED)
                .orElseThrow(() -> new ConflictException("PHASE_NOT_READY",
                        "No confirmed requirements found. Complete requirements extraction first."));

        List<ProjectRequirement> requirements = projectRequirementRepository
                .findByVersionIdOrderByDisplayOrder(confirmedVersion.getId());

        // Reuse the same formatting as the sprint planner (by category)
        return promptBuilder.buildSprintPlannerStaticContent(
                requirements, confirmedVersion.getVersion(), null);
    }

    private String loadConfirmedAdrsJson(UUID projectId) {
        List<ArchitectureDecisionRecord> adrs = adrRepository.findByProjectIdOrderByDisplayOrderAsc(projectId);
        if (adrs.isEmpty()) {
            throw new ConflictException("PHASE_NOT_READY", "No confirmed ADRs found. Complete Phase 2 first.");
        }

        // Build JSON representation of all ADRs with their options
        ArrayNode adrsArray = objectMapper.createArrayNode();
        for (ArchitectureDecisionRecord adr : adrs) {
            ObjectNode adrNode = objectMapper.createObjectNode();
            adrNode.put("title", adr.getTitle());
            adrNode.put("context", adr.getContext());
            adrNode.put("recommendation", adr.getRecommendation());
            adrNode.put("reasoning", adr.getReasoning());

            ArrayNode optionsArray = objectMapper.createArrayNode();
            List<AdrOption> options = adrOptionRepository.findByAdrIdOrderByDisplayOrderAsc(adr.getId());
            for (AdrOption opt : options) {
                ObjectNode optNode = objectMapper.createObjectNode();
                optNode.put("name", opt.getName());
                optNode.put("recommended", opt.isRecommended());

                ArrayNode prosArray = objectMapper.createArrayNode();
                if (opt.getPros() != null) opt.getPros().forEach(prosArray::add);
                optNode.set("pros", prosArray);

                ArrayNode consArray = objectMapper.createArrayNode();
                if (opt.getCons() != null) opt.getCons().forEach(consArray::add);
                optNode.set("cons", consArray);

                optionsArray.add(optNode);
            }
            adrNode.set("options", optionsArray);
            adrsArray.add(adrNode);
        }

        return adrsArray.toString();
    }

    private String buildEpicTicketsJson(Epic epic) {
        // Get the epic's ticket for context
        Ticket epicTicket = ticketRepository.findById(epic.getTicketId()).orElse(null);

        ArrayNode ticketsArray = objectMapper.createArrayNode();

        // Add stories and their tasks
        List<Story> stories = storyRepository.findByEpicIdOrderByDisplayOrderAsc(epic.getId());
        for (Story story : stories) {
            Ticket storyTicket = ticketRepository.findById(story.getTicketId()).orElse(null);
            if (storyTicket != null) {
                ticketsArray.add(ticketToJsonNode(storyTicket));
            }

            List<Task> tasks = taskRepository.findByStoryIdOrderByDisplayOrderAsc(story.getId());
            for (Task task : tasks) {
                Ticket taskTicket = ticketRepository.findById(task.getTicketId()).orElse(null);
                if (taskTicket != null) {
                    ticketsArray.add(ticketToJsonNode(taskTicket));
                }
            }
        }

        return ticketsArray.toString();
    }

    private ObjectNode ticketToJsonNode(Ticket ticket) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("displayId", ticket.getDisplayId());
        node.put("title", ticket.getTitle());
        node.put("description", ticket.getDescription() != null ? ticket.getDescription() : "");
        node.put("type", ticket.getType().name());
        node.put("storyPoints", ticket.getStoryPoints() != null ? ticket.getStoryPoints() : 0);
        node.put("parentDisplayId", ticket.getParentDisplayId() != null ? ticket.getParentDisplayId() : "");
        return node;
    }

    private String buildEnrichedTicketSummaries(UUID projectId, List<Epic> epics) {
        StringBuilder summaries = new StringBuilder();

        for (Epic epic : epics) {
            Ticket epicTicket = ticketRepository.findById(epic.getTicketId()).orElse(null);
            String epicTitle = epicTicket != null ? epicTicket.getTitle() : "Unknown";

            List<Story> stories = storyRepository.findByEpicIdOrderByDisplayOrderAsc(epic.getId());
            for (Story story : stories) {
                Ticket storyTicket = ticketRepository.findById(story.getTicketId()).orElse(null);
                if (storyTicket != null) {
                    summaries.append(buildTicketSummaryLine(storyTicket, epicTitle));
                }

                List<Task> tasks = taskRepository.findByStoryIdOrderByDisplayOrderAsc(story.getId());
                for (Task task : tasks) {
                    Ticket taskTicket = ticketRepository.findById(task.getTicketId()).orElse(null);
                    if (taskTicket != null) {
                        summaries.append(buildTicketSummaryLine(taskTicket, epicTitle));
                    }
                }
            }
        }

        return summaries.toString();
    }

    private String buildTicketSummaryLine(Ticket ticket, String epicTitle) {
        // Condensed format: ~30-50 tokens per ticket vs ~200 for full description
        String archNotes = "";
        if (ticket.getDescription() != null && ticket.getDescription().contains("--- Architecture Context ---")) {
            int archIdx = ticket.getDescription().indexOf("--- Architecture Context ---");
            archNotes = ticket.getDescription().substring(archIdx + 29).trim();
            if (archNotes.length() > 150) {
                archNotes = archNotes.substring(0, 150) + "...";
            }
        }

        List<String> withinEpicDeps = ticketService.getDependsOnDisplayIds(ticket.getId());
        String depsStr = withinEpicDeps.isEmpty() ? "none" : String.join(", ", withinEpicDeps);

        return ticket.getDisplayId() + " | " + ticket.getType().name() + " | " +
                epicTitle + " | \"" + ticket.getTitle() + "\" | " +
                "arch: " + (archNotes.isEmpty() ? "none" : archNotes) + " | " +
                "within-epic deps: [" + depsStr + "]\n";
    }

    private void addDependencyByDisplayId(UUID projectId, String fromDisplayId, String toDisplayId) {
        if (fromDisplayId == null || toDisplayId == null || fromDisplayId.isBlank() || toDisplayId.isBlank()) return;
        if (fromDisplayId.equals(toDisplayId)) return;

        try {
            Ticket fromTicket = ticketService.getTicketByDisplayId(projectId, fromDisplayId);
            Ticket toTicket = ticketService.getTicketByDisplayId(projectId, toDisplayId);
            ticketService.addDependency(fromTicket.getId(), toTicket.getId());
        } catch (Exception e) {
            log.warn("Could not add dependency {} → {}: {}", fromDisplayId, toDisplayId, e.getMessage());
        }
    }

    // ── Result Records ──

    public record EnrichmentProgress(
            int completedEpics,
            int totalEpics,
            String currentEpic,
            String status,
            String errorMessage
    ) {}

    public record EnrichmentOutput(
            int totalEpicsEnriched,
            CrossEpicDependencyResult crossEpicDependencies,
            String crossEpicRawJson
    ) {}
}
