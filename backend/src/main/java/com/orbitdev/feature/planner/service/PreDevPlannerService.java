package com.orbitdev.feature.planner.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orbitdev.feature.planner.dto.CrossEpicDependencyResult;
import com.orbitdev.feature.planner.dto.EpicEnrichmentResult;
import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.project.model.ProjectPhase;
import com.orbitdev.shared.project.service.ProjectService;
import com.orbitdev.shared.review.model.ReviewSession;
import com.orbitdev.shared.review.model.ReviewStatus;
import com.orbitdev.shared.review.repository.ReviewSessionRepository;
import com.orbitdev.shared.review.service.ReviewService;
import com.orbitdev.shared.ticket.model.Ticket;
import com.orbitdev.shared.ticket.model.TicketDependency;
import com.orbitdev.shared.ticket.model.TicketStatus;
import com.orbitdev.shared.ticket.model.TicketType;
import com.orbitdev.shared.ticket.repository.TicketDependencyRepository;
import com.orbitdev.shared.ticket.repository.TicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class PreDevPlannerService {

    private static final Logger log = LoggerFactory.getLogger(PreDevPlannerService.class);
    private static final String PHASE = "DEV_PLANNING";

    private final EpicEnrichmentOrchestrator enrichmentOrchestrator;
    private final DependencyGraphService dependencyGraphService;
    private final ProjectService projectService;
    private final ReviewService reviewService;
    private final ReviewSessionRepository reviewSessionRepository;
    private final TicketRepository ticketRepository;
    private final TicketDependencyRepository ticketDependencyRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTx;

    public PreDevPlannerService(EpicEnrichmentOrchestrator enrichmentOrchestrator,
                                 DependencyGraphService dependencyGraphService,
                                 ProjectService projectService,
                                 ReviewService reviewService,
                                 ReviewSessionRepository reviewSessionRepository,
                                 TicketRepository ticketRepository,
                                 TicketDependencyRepository ticketDependencyRepository,
                                 ObjectMapper objectMapper,
                                 PlatformTransactionManager txManager) {
        this.enrichmentOrchestrator = enrichmentOrchestrator;
        this.dependencyGraphService = dependencyGraphService;
        this.projectService = projectService;
        this.reviewService = reviewService;
        this.reviewSessionRepository = reviewSessionRepository;
        this.ticketRepository = ticketRepository;
        this.ticketDependencyRepository = ticketDependencyRepository;
        this.objectMapper = objectMapper;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Free DB read — returns existing pending or confirmed plan if any.
     * Hydrates ticketDetails on the fly if the stored JSON predates that field.
     */
    @Transactional(readOnly = true)
    public DevPlanResponse getExistingPlan(UUID projectId) {
        projectService.getProject(projectId);

        Optional<ReviewSession> pending = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.PENDING_REVIEW);
        if (pending.isPresent()) {
            return hydrateIfNeeded(projectId, parseReviewSession(pending.get()));
        }

        Optional<ReviewSession> confirmed = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.CONFIRMED);
        if (confirmed.isPresent()) {
            return hydrateIfNeeded(projectId, parseReviewSession(confirmed.get()));
        }

        return null;
    }

    /**
     * If ticketDetails is null or empty (plan stored before that field existed),
     * hydrate it from current ticket data in the database.
     */
    private DevPlanResponse hydrateIfNeeded(UUID projectId, DevPlanResponse response) {
        if (response == null) return null;
        if (response.ticketDetails() != null && !response.ticketDetails().isEmpty()) return response;

        log.info("Hydrating ticketDetails for project {} — stored plan predates this field", projectId);
        Map<String, DevPlanResponse.TicketDetailDto> details = buildTicketDetailsFromDb(projectId, response);
        return new DevPlanResponse(response.queue(), response.dependencyGraph(), response.criticalPath(), details);
    }

    /**
     * Builds ticketDetails map from current DB state — used to hydrate old stored plans.
     */
    private Map<String, DevPlanResponse.TicketDetailDto> buildTicketDetailsFromDb(UUID projectId, DevPlanResponse response) {
        List<Ticket> allTickets = ticketRepository.findByProjectIdOrderByCreatedAtAsc(projectId);
        Map<String, Ticket> ticketsByDisplayId = allTickets.stream()
                .collect(Collectors.toMap(Ticket::getDisplayId, t -> t, (a, b) -> a));

        // Build dependency lookup from the stored graph edges
        Map<String, List<String>> depsPerTask = new LinkedHashMap<>();
        if (response.dependencyGraph() != null) {
            for (DevPlanResponse.DependencyEdgeDto edge : response.dependencyGraph()) {
                depsPerTask.computeIfAbsent(edge.from(), k -> new ArrayList<>()).add(edge.to());
            }
        }

        List<Ticket> taskTickets = allTickets.stream()
                .filter(t -> t.getType() == TicketType.TASK)
                .toList();

        return buildTicketDetails(taskTickets, ticketsByDisplayId, depsPerTask);
    }

    /**
     * Returns enrichment progress (how many epics are done).
     */
    @Transactional(readOnly = true)
    public EpicEnrichmentOrchestrator.EnrichmentProgress getEnrichmentProgress(UUID projectId) {
        return enrichmentOrchestrator.getProgress(projectId);
    }

    /**
     * Runs the full pipeline: Stage A (per-epic enrichment) + Stage B (cross-epic deps) + Stage C (topological sort).
     * Creates a review session with the resulting plan for user review.
     */
    public DevPlanResponse generate(UUID projectId) {
        projectService.validatePhase(projectId, ProjectPhase.DEV_PLANNING);

        // Guard: return existing pending session without re-running
        Optional<ReviewSession> existingPending = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.PENDING_REVIEW);
        if (existingPending.isPresent()) {
            log.info("Returning existing pending dev plan for project {} — no re-generation needed", projectId);
            DevPlanResponse existing = parseReviewSession(existingPending.get());
            if (existing != null) return existing;
        }

        // Reset enrichment if re-generating (has its own @Transactional)
        enrichmentOrchestrator.resetEnrichment(projectId);

        // Stages A + B: enrichment (each epic commits independently via REQUIRES_NEW)
        EpicEnrichmentOrchestrator.EnrichmentOutput enrichmentOutput =
                enrichmentOrchestrator.runEnrichment(projectId);

        // Stage C: build queue + store review session (in its own transaction)
        return requiresNewTx.execute(status -> {
            DevPlanResponse response = buildQueueFromDependencies(projectId);
            String planJson = serializeDevPlanResponse(response);
            reviewService.createReviewSession(projectId, PHASE, planJson);
            return response;
        });
    }

    /**
     * Revises the plan based on user feedback.
     * For ordering changes, re-runs Stage C only (no Claude, instant).
     * For enrichment changes, would re-run the specific epic (future enhancement).
     * Currently: re-runs Stages A+B+C from scratch for simplicity.
     */
    public DevPlanResponse revise(UUID projectId, String feedback) {
        projectService.validatePhase(projectId, ProjectPhase.DEV_PLANNING);
        reviewService.getPendingReview(projectId, PHASE); // ensures there's a pending review

        // Reset and clear in their own transactions
        enrichmentOrchestrator.resetEnrichment(projectId);
        requiresNewTx.executeWithoutResult(status -> clearTicketDependencies(projectId));

        // Re-run enrichment (each epic commits independently via REQUIRES_NEW)
        EpicEnrichmentOrchestrator.EnrichmentOutput enrichmentOutput =
                enrichmentOrchestrator.runEnrichment(projectId);

        // Build queue + store review session (in its own transaction)
        return requiresNewTx.execute(status -> {
            DevPlanResponse response = buildQueueFromDependencies(projectId);
            reviewService.submitFeedback(projectId, PHASE, feedback);
            String planJson = serializeDevPlanResponse(response);
            reviewService.createReviewSession(projectId, PHASE, planJson);
            return response;
        });
    }

    /**
     * Confirms the dev plan: sets ticket statuses, queue positions, advances phase.
     */
    @Transactional
    public ConfirmResponse confirm(UUID projectId) {
        projectService.validatePhase(projectId, ProjectPhase.DEV_PLANNING);

        ReviewSession session = reviewService.getPendingReview(projectId, PHASE);
        DevPlanResponse plan = parseReviewSession(session);
        if (plan == null || plan.queue().isEmpty()) {
            throw new ConflictException("No valid plan to confirm");
        }

        // Set queue_position on each task ticket
        for (DevPlanResponse.QueueEntryDto entry : plan.queue()) {
            ticketRepository.findByProjectIdAndDisplayId(projectId, entry.ticketDisplayId())
                    .ifPresent(ticket -> {
                        ticket.setQueuePosition(entry.position());
                        ticketRepository.save(ticket);
                    });
        }

        // Set ticket statuses based on the queue
        Map<String, TicketStatus> statuses = new LinkedHashMap<>();
        for (int i = 0; i < plan.queue().size(); i++) {
            DevPlanResponse.QueueEntryDto entry = plan.queue().get(i);
            if (i == 0) {
                statuses.put(entry.ticketDisplayId(), TicketStatus.READY);
            } else if (entry.dependsOn() != null && !entry.dependsOn().isEmpty()) {
                statuses.put(entry.ticketDisplayId(), TicketStatus.BLOCKED);
            } else {
                statuses.put(entry.ticketDisplayId(), TicketStatus.PENDING);
            }
        }

        for (Map.Entry<String, TicketStatus> statusEntry : statuses.entrySet()) {
            ticketRepository.findByProjectIdAndDisplayId(projectId, statusEntry.getKey())
                    .ifPresent(ticket -> {
                        ticket.setStatus(statusEntry.getValue());
                        ticketRepository.save(ticket);
                    });
        }

        reviewService.confirm(projectId, PHASE);
        projectService.advancePhase(projectId, ProjectPhase.DEV_PLANNING, ProjectPhase.DEVELOPMENT);

        log.info("Dev plan confirmed for project {} — {} tasks queued", projectId, plan.queue().size());

        return new ConfirmResponse(projectId.toString(), "DEVELOPMENT",
                plan.queue().size(), plan.criticalPath().size());
    }

    // ── Private: Stage C — Queue building ──

    private DevPlanResponse buildQueueFromDependencies(UUID projectId) {
        // Load all task-level tickets
        List<Ticket> taskTickets = ticketRepository
                .findByProjectIdAndTypeOrderByCreatedAtAsc(projectId, TicketType.TASK);

        if (taskTickets.isEmpty()) {
            return new DevPlanResponse(List.of(), List.of(), List.of(), Map.of());
        }

        Set<String> taskDisplayIds = taskTickets.stream()
                .map(Ticket::getDisplayId)
                .collect(Collectors.toSet());

        // Load all ticket dependencies and convert to DependencyEdge format
        List<DependencyGraphService.DependencyEdge> edges = loadDependencyEdges(projectId, taskDisplayIds);

        // Validate (no cycles, valid IDs)
        edges = dependencyGraphService.buildAndValidate(edges, taskDisplayIds);

        // Topological sort → sequential queue
        List<DependencyGraphService.QueueEntry> queue = dependencyGraphService.topologicalSort(edges, taskTickets);

        // Critical path
        List<String> criticalPath = dependencyGraphService.findCriticalPath(edges, taskTickets);

        // Build lookup maps for all tickets (including epics/stories for hierarchy)
        List<Ticket> allTickets = ticketRepository.findByProjectIdOrderByCreatedAtAsc(projectId);
        Map<String, Ticket> ticketsByDisplayId = allTickets.stream()
                .collect(Collectors.toMap(Ticket::getDisplayId, t -> t, (a, b) -> a));

        // Build dependency lookup per task
        Map<String, List<String>> depsPerTask = new LinkedHashMap<>();
        for (DependencyGraphService.DependencyEdge edge : edges) {
            depsPerTask.computeIfAbsent(edge.from(), k -> new ArrayList<>()).add(edge.to());
        }

        // Convert to response DTOs
        List<DevPlanResponse.QueueEntryDto> queueDtos = queue.stream()
                .map(e -> new DevPlanResponse.QueueEntryDto(
                        e.position(),
                        e.ticketDisplayId(),
                        ticketsByDisplayId.containsKey(e.ticketDisplayId())
                                ? ticketsByDisplayId.get(e.ticketDisplayId()).getTitle() : "",
                        e.rationale(),
                        e.dependsOn()
                ))
                .toList();

        List<DevPlanResponse.DependencyEdgeDto> edgeDtos = edges.stream()
                .map(e -> new DevPlanResponse.DependencyEdgeDto(e.from(), e.to(), e.reason()))
                .toList();

        // Build ticket details map for hover tooltips
        Map<String, DevPlanResponse.TicketDetailDto> ticketDetails = buildTicketDetails(
                taskTickets, ticketsByDisplayId, depsPerTask);

        return new DevPlanResponse(queueDtos, edgeDtos, criticalPath, ticketDetails);
    }

    private Map<String, DevPlanResponse.TicketDetailDto> buildTicketDetails(
            List<Ticket> taskTickets,
            Map<String, Ticket> ticketsByDisplayId,
            Map<String, List<String>> depsPerTask) {

        Map<String, DevPlanResponse.TicketDetailDto> details = new LinkedHashMap<>();

        for (Ticket task : taskTickets) {
            String parentDisplayId = task.getParentDisplayId();
            String parentTitle = null;
            String epicDisplayId = null;
            String epicTitle = null;

            // Walk up hierarchy: task → story → epic
            if (parentDisplayId != null) {
                Ticket parent = ticketsByDisplayId.get(parentDisplayId);
                if (parent != null) {
                    parentTitle = parent.getTitle();
                    if (parent.getType() == TicketType.EPIC) {
                        epicDisplayId = parent.getDisplayId();
                        epicTitle = parent.getTitle();
                    } else {
                        // Parent is a story — find its epic
                        epicDisplayId = parent.getParentDisplayId();
                        if (epicDisplayId != null) {
                            Ticket epic = ticketsByDisplayId.get(epicDisplayId);
                            epicTitle = epic != null ? epic.getTitle() : null;
                        }
                    }
                }
            }

            // Parse time estimates from description JSON-like annotations if stored,
            // otherwise these will be null (time estimates live in sprint plan JSONB, not on ticket entity)
            details.put(task.getDisplayId(), new DevPlanResponse.TicketDetailDto(
                    task.getDisplayId(),
                    task.getTitle(),
                    task.getDescription(),
                    task.getType().name(),
                    task.getStoryPoints(),
                    null, // humanDevHours — not stored on ticket entity
                    null, // vibeCodingHours — not stored on ticket entity
                    parentDisplayId,
                    parentTitle,
                    epicDisplayId,
                    epicTitle,
                    task.getStatus().name(),
                    depsPerTask.getOrDefault(task.getDisplayId(), List.of())
            ));
        }

        return details;
    }

    private List<DependencyGraphService.DependencyEdge> loadDependencyEdges(UUID projectId, Set<String> taskDisplayIds) {
        // Load all tickets for this project to build a displayId → UUID map
        List<Ticket> allTickets = ticketRepository.findByProjectIdOrderByCreatedAtAsc(projectId);
        Map<UUID, String> idToDisplayId = allTickets.stream()
                .collect(Collectors.toMap(Ticket::getId, Ticket::getDisplayId));

        List<DependencyGraphService.DependencyEdge> edges = new ArrayList<>();

        for (Ticket ticket : allTickets) {
            if (!taskDisplayIds.contains(ticket.getDisplayId())) continue;

            List<TicketDependency> deps = ticketDependencyRepository.findByTicketId(ticket.getId());
            for (TicketDependency dep : deps) {
                String fromDisplayId = ticket.getDisplayId();
                String toDisplayId = idToDisplayId.get(dep.getDependsOnId());
                if (toDisplayId != null && taskDisplayIds.contains(toDisplayId)) {
                    edges.add(new DependencyGraphService.DependencyEdge(fromDisplayId, toDisplayId, ""));
                }
            }
        }

        return edges;
    }

    private void clearTicketDependencies(UUID projectId) {
        List<Ticket> tickets = ticketRepository.findByProjectIdOrderByCreatedAtAsc(projectId);
        for (Ticket ticket : tickets) {
            List<TicketDependency> deps = ticketDependencyRepository.findByTicketId(ticket.getId());
            ticketDependencyRepository.deleteAll(deps);
        }
    }

    // ── Serialization helpers ──

    private String serializeDevPlanResponse(DevPlanResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (Exception e) {
            log.error("Failed to serialize dev plan response: {}", e.getMessage());
            throw new ConflictException("Failed to serialize plan output");
        }
    }

    private DevPlanResponse parseReviewSession(ReviewSession session) {
        try {
            return objectMapper.readValue(session.getAgentOutput(), DevPlanResponse.class);
        } catch (Exception e) {
            log.warn("Failed to parse stored dev plan: {}", e.getMessage());
            return null;
        }
    }

    // ── Response Records ──

    public record DevPlanResponse(
            List<QueueEntryDto> queue,
            List<DependencyEdgeDto> dependencyGraph,
            List<String> criticalPath,
            Map<String, TicketDetailDto> ticketDetails
    ) {
        public record QueueEntryDto(
                int position,
                String ticketDisplayId,
                String ticketTitle,
                String rationale,
                List<String> dependsOn
        ) {}

        public record DependencyEdgeDto(
                String from,
                String to,
                String reason
        ) {}

        public record TicketDetailDto(
                String displayId,
                String title,
                String description,
                String type,
                Integer storyPoints,
                Double humanDevHours,
                Double vibeCodingHours,
                String parentDisplayId,
                String parentTitle,
                String epicDisplayId,
                String epicTitle,
                String status,
                List<String> dependsOn
        ) {}
    }

    public record ConfirmResponse(
            String projectId,
            String phase,
            int totalTasksQueued,
            int criticalPathLength
    ) {}
}
