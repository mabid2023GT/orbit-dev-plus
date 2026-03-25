package com.orbitdev.feature.adr.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orbitdev.feature.adr.dto.AdrResponse;
import com.orbitdev.feature.adr.dto.AdrResponse.AdrDto;
import com.orbitdev.feature.adr.dto.AdrResponse.AdrOptionDto;
import com.orbitdev.feature.adr.dto.AdrResponse.NewTicketDto;
import com.orbitdev.feature.adr.dto.AdrResponse.TicketUpdateDto;
import com.orbitdev.feature.adr.model.AdrOption;
import com.orbitdev.feature.adr.model.ArchitectureDecisionRecord;
import com.orbitdev.feature.adr.repository.AdrOptionRepository;
import com.orbitdev.feature.adr.repository.AdrRepository;
import com.orbitdev.feature.sprint.model.SprintPlan;
import com.orbitdev.feature.sprint.repository.SprintPlanRepository;
import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.exception.ValidationException;
import com.orbitdev.shared.project.model.Project;
import com.orbitdev.shared.project.model.ProjectPhase;
import com.orbitdev.shared.project.service.ProjectService;
import com.orbitdev.shared.review.model.ReviewSession;
import com.orbitdev.shared.review.model.ReviewStatus;
import com.orbitdev.shared.review.repository.ReviewSessionRepository;
import com.orbitdev.shared.review.service.ReviewService;
import com.orbitdev.shared.ticket.model.Ticket;
import com.orbitdev.shared.ticket.model.TicketType;
import com.orbitdev.shared.ticket.repository.TicketRepository;
import com.orbitdev.shared.ticket.service.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AdrGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(AdrGeneratorService.class);
    private static final String PHASE = "ADR_GENERATION";

    private final AdrAgentService adrAgentService;
    private final ProjectService projectService;
    private final ReviewService reviewService;
    private final ReviewSessionRepository reviewSessionRepository;
    private final TicketService ticketService;
    private final TicketRepository ticketRepository;
    private final SprintPlanRepository sprintPlanRepository;
    private final AdrRepository adrRepository;
    private final AdrOptionRepository adrOptionRepository;
    private final ObjectMapper objectMapper;

    public AdrGeneratorService(AdrAgentService adrAgentService, ProjectService projectService,
                                ReviewService reviewService, ReviewSessionRepository reviewSessionRepository,
                                TicketService ticketService, TicketRepository ticketRepository,
                                SprintPlanRepository sprintPlanRepository,
                                AdrRepository adrRepository, AdrOptionRepository adrOptionRepository,
                                ObjectMapper objectMapper) {
        this.adrAgentService = adrAgentService;
        this.projectService = projectService;
        this.reviewService = reviewService;
        this.reviewSessionRepository = reviewSessionRepository;
        this.ticketService = ticketService;
        this.ticketRepository = ticketRepository;
        this.sprintPlanRepository = sprintPlanRepository;
        this.adrRepository = adrRepository;
        this.adrOptionRepository = adrOptionRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public AdrResponse getExistingAdrs(UUID projectId) {
        projectService.getProject(projectId);

        Optional<ReviewSession> pending = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.PENDING_REVIEW);

        if (pending.isPresent()) {
            return parseReviewSession(projectId, pending.get());
        }

        Optional<ReviewSession> confirmed = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.CONFIRMED);

        if (confirmed.isPresent()) {
            return parseReviewSession(projectId, confirmed.get());
        }

        return null;
    }

    @Transactional
    public AdrResponse generate(UUID projectId) {
        Project project = projectService.getProject(projectId);
        projectService.validatePhase(projectId, ProjectPhase.ADR_GENERATION);

        // Guard: return existing pending session without calling Claude
        Optional<ReviewSession> existingPending = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.PENDING_REVIEW);
        if (existingPending.isPresent()) {
            log.info("Returning existing pending ADR review session for project {} — no Claude call needed", projectId);
            AdrResponse existing = parseReviewSession(projectId, existingPending.get());
            if (existing != null) return existing;
        }

        ConfirmedBacklog backlog = loadConfirmedBacklog(projectId);

        AdrAgentService.AdrAgentResult result = adrAgentService.generate(
                backlog.backlogJson, project.getName(), project.getDescription(),
                backlog.totalTickets, backlog.totalStoryPoints);

        ReviewSession session = reviewService.createReviewSession(projectId, PHASE, result.rawJson());

        return buildResponse(projectId, session.getId(), result.parsed());
    }

    @Transactional
    public AdrResponse revise(UUID projectId, String feedback) {
        Project project = projectService.getProject(projectId);
        projectService.validatePhase(projectId, ProjectPhase.ADR_GENERATION);

        ReviewSession pendingReview = reviewService.getPendingReview(projectId, PHASE);
        String previousOutput = pendingReview.getAgentOutput();

        ConfirmedBacklog backlog = loadConfirmedBacklog(projectId);

        AdrAgentService.AdrAgentResult result = adrAgentService.revise(
                backlog.backlogJson, project.getName(), project.getDescription(),
                backlog.totalTickets, backlog.totalStoryPoints,
                previousOutput, feedback);

        reviewService.submitFeedback(projectId, PHASE, feedback);
        ReviewSession session = reviewService.createReviewSession(projectId, PHASE, result.rawJson());

        return buildResponse(projectId, session.getId(), result.parsed());
    }

    @Transactional
    public ConfirmResponse confirm(UUID projectId) {
        projectService.validatePhase(projectId, ProjectPhase.ADR_GENERATION);

        // Guard: don't allow double-confirm
        if (!adrRepository.findByProjectIdOrderByDisplayOrderAsc(projectId).isEmpty()) {
            throw new ConflictException("PHASE_ALREADY_CONFIRMED", "ADRs already confirmed");
        }

        ReviewSession session = reviewService.getPendingReview(projectId, PHASE);
        JsonNode agentOutput;
        try {
            agentOutput = objectMapper.readTree(session.getAgentOutput());
        } catch (Exception e) {
            log.error("Failed to parse ADR JSON for project {}: {}", projectId, e.getMessage());
            throw new ConflictException("Invalid agent output stored in review session");
        }

        validateAgentOutputStructure(agentOutput);

        // 1. Store ADR entities
        int adrCount = 0;
        JsonNode adrsNode = agentOutput.get("adrs");
        int displayOrder = 0;
        for (JsonNode adrNode : adrsNode) {
            ArchitectureDecisionRecord adr = new ArchitectureDecisionRecord();
            adr.setProjectId(projectId);
            adr.setTitle(adrNode.path("title").asText());
            adr.setContext(adrNode.path("context").asText());
            adr.setRecommendation(adrNode.path("recommendation").asText());
            adr.setReasoning(adrNode.path("reasoning").asText());
            adr.setStatus("CONFIRMED");
            adr.setDisplayOrder(displayOrder++);
            adr.setConfirmedAt(Instant.now());
            adr = adrRepository.save(adr);
            adrCount++;

            int optionOrder = 0;
            for (JsonNode optNode : adrNode.path("options")) {
                AdrOption option = new AdrOption();
                option.setAdrId(adr.getId());
                option.setName(optNode.path("name").asText());
                option.setRecommended(optNode.path("recommended").asBoolean(false));
                option.setDisplayOrder(optionOrder++);

                List<String> pros = new ArrayList<>();
                for (JsonNode p : optNode.path("pros")) pros.add(p.asText());
                option.setPros(pros);

                List<String> cons = new ArrayList<>();
                for (JsonNode c : optNode.path("cons")) cons.add(c.asText());
                option.setCons(cons);

                adrOptionRepository.save(option);
            }
        }

        // 2. Apply ticket updates (append architecture context)
        int ticketsUpdated = 0;
        for (JsonNode updateNode : agentOutput.path("ticketUpdates")) {
            String displayId = updateNode.path("ticketDisplayId").asText();
            String contextToAdd = updateNode.path("addToDescription").asText();
            if (displayId.isBlank() || contextToAdd.isBlank()) continue;

            try {
                Ticket ticket = ticketService.getTicketByDisplayId(projectId, displayId);
                String existing = ticket.getDescription() != null ? ticket.getDescription() : "";
                ticket.setDescription(existing + "\n\n--- Architecture Context ---\n" + contextToAdd);
                ticketRepository.save(ticket);
                ticketsUpdated++;
            } catch (Exception e) {
                log.warn("Could not update ticket {} with architecture context: {}", displayId, e.getMessage());
            }
        }

        // 3. Create new infra tickets if agent suggested them
        int newTicketsCreated = 0;
        for (JsonNode newTicketNode : agentOutput.path("newTickets")) {
            String title = newTicketNode.path("title").asText();
            if (title.isBlank()) continue;

            String description = newTicketNode.path("description").asText();
            int storyPoints = newTicketNode.path("storyPoints").asInt(0);
            String parentDisplayId = newTicketNode.path("parentDisplayId").asText(null);
            String typeStr = newTicketNode.path("type").asText("TASK");

            TicketType type;
            try {
                type = TicketType.valueOf(typeStr);
            } catch (IllegalArgumentException e) {
                type = TicketType.TASK;
            }

            ticketService.createTicket(projectId, title, description, type, storyPoints, parentDisplayId);
            newTicketsCreated++;
        }

        log.info("ADR confirm for project {}: {} ADRs stored, {} tickets updated, {} new tickets created",
                projectId, adrCount, ticketsUpdated, newTicketsCreated);

        // 4. Mark review confirmed and advance phase
        reviewService.confirm(projectId, PHASE);
        projectService.advancePhase(projectId, ProjectPhase.ADR_GENERATION, ProjectPhase.DEV_PLANNING);

        return new ConfirmResponse(projectId.toString(), "DEV_PLANNING", adrCount, ticketsUpdated, newTicketsCreated);
    }

    // ── Private helpers ──

    private ConfirmedBacklog loadConfirmedBacklog(UUID projectId) {
        SprintPlan sprintPlan = sprintPlanRepository.findByProjectId(projectId)
                .orElseThrow(() -> new ConflictException("PHASE_NOT_READY",
                        "Sprint plan not confirmed yet. Complete Phase 1 first."));

        if (!"CONFIRMED".equals(sprintPlan.getStatus())) {
            throw new ConflictException("PHASE_NOT_READY",
                    "Sprint plan not confirmed yet. Complete Phase 1 first.");
        }

        // Get the confirmed review session for sprint planning to get the backlog JSON
        ReviewSession confirmedSprint = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, "SPRINT_PLANNING", ReviewStatus.CONFIRMED)
                .orElseThrow(() -> new ConflictException("PHASE_NOT_READY",
                        "Sprint plan review not confirmed. Complete Phase 1 first."));

        return new ConfirmedBacklog(
                confirmedSprint.getAgentOutput(),
                sprintPlan.getTotalTickets() != null ? sprintPlan.getTotalTickets() : 0,
                sprintPlan.getTotalStoryPoints() != null ? sprintPlan.getTotalStoryPoints() : 0
        );
    }

    private void validateAgentOutputStructure(JsonNode agentOutput) {
        if (!agentOutput.has("adrs") || !agentOutput.get("adrs").isArray()) {
            throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                    "Agent produced an invalid response — missing 'adrs' array. Please try again.");
        }
        JsonNode adrs = agentOutput.get("adrs");
        if (adrs.isEmpty()) {
            throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                    "Agent produced an empty response — no ADRs found. Please try again.");
        }
        for (JsonNode adr : adrs) {
            if (!adr.has("title") || adr.path("title").asText().isBlank()) {
                throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                        "Agent produced an invalid response — ADR missing title. Please try again.");
            }
            if (!adr.has("options") || !adr.get("options").isArray() || adr.get("options").isEmpty()) {
                throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                        "Agent produced an invalid response — ADR '" + adr.path("title").asText()
                                + "' missing options. Please try again.");
            }
        }
    }

    private AdrResponse parseReviewSession(UUID projectId, ReviewSession session) {
        try {
            JsonNode parsed = objectMapper.readTree(session.getAgentOutput());
            return buildResponse(projectId, session.getId(), parsed);
        } catch (Exception e) {
            log.warn("Failed to parse stored ADR review session for project {}: {}", projectId, e.getMessage());
            return null;
        }
    }

    private AdrResponse buildResponse(UUID projectId, UUID reviewSessionId, JsonNode parsed) {
        if (!parsed.has("adrs") || !parsed.get("adrs").isArray()) {
            throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                    "Agent produced an invalid response. Please try again.");
        }

        List<AdrDto> adrs = new ArrayList<>();
        for (JsonNode adrNode : parsed.get("adrs")) {
            List<AdrOptionDto> options = new ArrayList<>();
            for (JsonNode optNode : adrNode.path("options")) {
                List<String> pros = new ArrayList<>();
                for (JsonNode p : optNode.path("pros")) pros.add(p.asText());
                List<String> cons = new ArrayList<>();
                for (JsonNode c : optNode.path("cons")) cons.add(c.asText());

                options.add(new AdrOptionDto(
                        optNode.path("name").asText(),
                        pros, cons,
                        optNode.path("recommended").asBoolean(false)
                ));
            }

            adrs.add(new AdrDto(
                    adrNode.path("title").asText(),
                    adrNode.path("context").asText(),
                    options,
                    adrNode.path("recommendation").asText(),
                    adrNode.path("reasoning").asText()
            ));
        }

        List<TicketUpdateDto> ticketUpdates = new ArrayList<>();
        for (JsonNode updateNode : parsed.path("ticketUpdates")) {
            ticketUpdates.add(new TicketUpdateDto(
                    updateNode.path("ticketDisplayId").asText(),
                    updateNode.path("addToDescription").asText()
            ));
        }

        List<NewTicketDto> newTickets = new ArrayList<>();
        for (JsonNode newNode : parsed.path("newTickets")) {
            newTickets.add(new NewTicketDto(
                    newNode.path("title").asText(),
                    newNode.path("description").asText(),
                    newNode.path("type").asText("TASK"),
                    newNode.path("storyPoints").asInt(0),
                    newNode.path("parentDisplayId").asText(null)
            ));
        }

        return new AdrResponse(adrs, ticketUpdates, newTickets);
    }

    private record ConfirmedBacklog(String backlogJson, int totalTickets, int totalStoryPoints) {}

    public record ConfirmResponse(String projectId, String phase, int adrCount,
                                    int ticketsUpdated, int newTicketsCreated) {}
}
