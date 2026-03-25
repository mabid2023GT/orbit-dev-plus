package com.orbitdev.feature.sprint.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orbitdev.feature.sprint.dto.SprintPlanResponse;
import com.orbitdev.feature.sprint.dto.SprintPlanResponse.EpicDto;
import com.orbitdev.feature.sprint.dto.SprintPlanResponse.StoryDto;
import com.orbitdev.feature.sprint.dto.SprintPlanResponse.TaskDto;
import com.orbitdev.feature.sprint.model.Epic;
import com.orbitdev.feature.sprint.model.SprintPlan;
import com.orbitdev.feature.sprint.model.Story;
import com.orbitdev.feature.sprint.model.Task;
import com.orbitdev.feature.sprint.repository.EpicRepository;
import com.orbitdev.feature.sprint.repository.SprintPlanRepository;
import com.orbitdev.feature.sprint.repository.StoryRepository;
import com.orbitdev.feature.sprint.repository.TaskRepository;
import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.exception.ValidationException;
import com.orbitdev.shared.project.model.Project;
import com.orbitdev.shared.project.model.ProjectPhase;
import com.orbitdev.shared.project.service.ProjectService;
import com.orbitdev.shared.requirements.model.ProjectRequirement;
import com.orbitdev.shared.requirements.model.RequirementVersion;
import com.orbitdev.shared.requirements.model.RequirementVersionStatus;
import com.orbitdev.shared.requirements.repository.ProjectRequirementRepository;
import com.orbitdev.shared.requirements.repository.RequirementVersionRepository;
import com.orbitdev.shared.review.model.ReviewSession;
import com.orbitdev.shared.review.model.ReviewStatus;
import com.orbitdev.shared.review.repository.ReviewSessionRepository;
import com.orbitdev.shared.review.service.ReviewService;
import com.orbitdev.shared.ticket.model.TicketType;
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
public class SprintPlannerService {

    private static final Logger log = LoggerFactory.getLogger(SprintPlannerService.class);
    private static final String PHASE = "SPRINT_PLANNING";

    private final SprintAgentService sprintAgentService;
    private final ProjectService projectService;
    private final ReviewService reviewService;
    private final ReviewSessionRepository reviewSessionRepository;
    private final TicketService ticketService;
    private final RequirementVersionRepository requirementVersionRepository;
    private final ProjectRequirementRepository projectRequirementRepository;
    private final SprintPlanRepository sprintPlanRepository;
    private final EpicRepository epicRepository;
    private final StoryRepository storyRepository;
    private final TaskRepository taskRepository;
    private final ObjectMapper objectMapper;

    public SprintPlannerService(SprintAgentService sprintAgentService, ProjectService projectService,
                                ReviewService reviewService, ReviewSessionRepository reviewSessionRepository,
                                TicketService ticketService,
                                RequirementVersionRepository requirementVersionRepository,
                                ProjectRequirementRepository projectRequirementRepository,
                                SprintPlanRepository sprintPlanRepository, EpicRepository epicRepository,
                                StoryRepository storyRepository, TaskRepository taskRepository,
                                ObjectMapper objectMapper) {
        this.sprintAgentService = sprintAgentService;
        this.projectService = projectService;
        this.reviewService = reviewService;
        this.reviewSessionRepository = reviewSessionRepository;
        this.ticketService = ticketService;
        this.requirementVersionRepository = requirementVersionRepository;
        this.projectRequirementRepository = projectRequirementRepository;
        this.sprintPlanRepository = sprintPlanRepository;
        this.epicRepository = epicRepository;
        this.storyRepository = storyRepository;
        this.taskRepository = taskRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public SprintPlanResponse getExistingPlan(UUID projectId) {
        projectService.getProject(projectId);

        Optional<ReviewSession> pending = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.PENDING_REVIEW);

        if (pending.isPresent()) {
            try {
                JsonNode parsed = objectMapper.readTree(pending.get().getAgentOutput());
                return buildResponse(projectId, pending.get().getId(), parsed);
            } catch (Exception e) {
                log.warn("Failed to parse stored review session for project {}: {}", projectId, e.getMessage());
                return null;
            }
        }

        Optional<ReviewSession> confirmed = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.CONFIRMED);

        if (confirmed.isPresent()) {
            try {
                JsonNode parsed = objectMapper.readTree(confirmed.get().getAgentOutput());
                return buildResponse(projectId, confirmed.get().getId(), parsed);
            } catch (Exception e) {
                log.warn("Failed to parse confirmed review session for project {}: {}", projectId, e.getMessage());
                return null;
            }
        }

        return null;
    }

    @Transactional
    public SprintPlanResponse generate(UUID projectId) {
        Project project = projectService.getProject(projectId);
        projectService.validatePhase(projectId, ProjectPhase.SPRINT_PLANNING);

        // Guard: if a pending review session already exists, return it
        Optional<ReviewSession> existingPending = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.PENDING_REVIEW);
        if (existingPending.isPresent()) {
            log.info("Returning existing pending review session for project {} — no Claude call needed", projectId);
            try {
                JsonNode parsed = objectMapper.readTree(existingPending.get().getAgentOutput());
                return buildResponse(projectId, existingPending.get().getId(), parsed);
            } catch (Exception e) {
                log.warn("Failed to parse existing session, regenerating: {}", e.getMessage());
            }
        }

        // Load structured requirements from latest CONFIRMED version
        ConfirmedRequirements confirmed = loadConfirmedRequirements(projectId);

        SprintAgentService.SprintAgentResult result = sprintAgentService.generate(
                confirmed.requirements, confirmed.version.getVersion(), project.getDescription());

        ReviewSession session = reviewService.createReviewSession(projectId, PHASE, result.rawJson());

        return buildResponse(projectId, session.getId(), result.parsed());
    }

    @Transactional
    public SprintPlanResponse revise(UUID projectId, String feedback) {
        projectService.validatePhase(projectId, ProjectPhase.SPRINT_PLANNING);
        Project project = projectService.getProject(projectId);

        ReviewSession pendingReview = reviewService.getPendingReview(projectId, PHASE);
        String previousOutput = pendingReview.getAgentOutput();

        // Load structured requirements (cached via prompt caching — no extra cost)
        ConfirmedRequirements confirmed = loadConfirmedRequirements(projectId);

        SprintAgentService.SprintAgentResult result = sprintAgentService.revise(
                confirmed.requirements, confirmed.version.getVersion(),
                project.getDescription(), previousOutput, feedback);

        reviewService.submitFeedback(projectId, PHASE, feedback);
        ReviewSession session = reviewService.createReviewSession(projectId, PHASE, result.rawJson());

        return buildResponse(projectId, session.getId(), result.parsed());
    }

    /**
     * Revises the sprint plan based on a requirement version change.
     * Builds structured feedback from the diff and calls the existing revision flow.
     * This is a cheap revision call, not a full regeneration.
     */
    @Transactional
    public SprintPlanResponse reviseFromRequirementChange(UUID projectId, String diffFeedback,
                                                           UUID newRequirementVersionId) {
        projectService.validatePhase(projectId, ProjectPhase.SPRINT_PLANNING);
        Project project = projectService.getProject(projectId);

        // Get existing sprint plan output to revise from
        ReviewSession latestReview = reviewSessionRepository
                .findTopByProjectIdAndPhaseOrderByIterationDesc(projectId, PHASE)
                .orElseThrow(() -> new ConflictException("REVIEW_NOT_PENDING",
                        "No sprint plan exists to revise"));
        String previousOutput = latestReview.getAgentOutput();

        // Load requirements from the NEW version
        List<ProjectRequirement> newRequirements = projectRequirementRepository
                .findByVersionIdOrderByDisplayOrder(newRequirementVersionId);
        RequirementVersion newVersion = requirementVersionRepository.findById(newRequirementVersionId)
                .orElseThrow(() -> new ConflictException("NOT_FOUND", "Requirement version not found"));

        SprintAgentService.SprintAgentResult result = sprintAgentService.revise(
                newRequirements, newVersion.getVersion(),
                project.getDescription(), previousOutput, diffFeedback);

        ReviewSession session = reviewService.createReviewSession(projectId, PHASE, result.rawJson());

        // Update sprint plan to point to new requirement version and clear outdated flag
        sprintPlanRepository.findByProjectId(projectId).ifPresent(plan -> {
            plan.setRequirementVersionId(newRequirementVersionId);
            plan.setOutdated(false);
            sprintPlanRepository.save(plan);
        });

        return buildResponse(projectId, session.getId(), result.parsed());
    }

    @Transactional
    public ConfirmResponse confirm(UUID projectId) {
        projectService.validatePhase(projectId, ProjectPhase.SPRINT_PLANNING);

        if (sprintPlanRepository.findByProjectId(projectId).isPresent()) {
            throw new ConflictException("PHASE_ALREADY_CONFIRMED", "Sprint plan already confirmed");
        }

        ReviewSession session = reviewService.getPendingReview(projectId, PHASE);
        JsonNode agentOutput;
        try {
            agentOutput = objectMapper.readTree(session.getAgentOutput());
        } catch (Exception e) {
            log.error("Failed to parse sprint plan JSON for project {}: {}", projectId, e.getMessage());
            throw new ConflictException("Invalid agent output stored in review session");
        }

        validateAgentOutputStructure(agentOutput);

        // Load the requirement version to link to the sprint plan
        ConfirmedRequirements confirmed = loadConfirmedRequirements(projectId);

        SprintPlan plan = new SprintPlan();
        plan.setProjectId(projectId);
        plan.setStatus("CONFIRMED");
        plan.setConfirmedAt(Instant.now());
        plan.setRequirementVersionId(confirmed.version.getId());
        plan = sprintPlanRepository.save(plan);

        int ticketCount = 0;
        int calculatedStoryPoints = 0;

        JsonNode epicsNode = agentOutput.get("epics");
        int epicOrder = 0;
        for (JsonNode epicNode : epicsNode) {
            var epicTicket = ticketService.createTicket(projectId,
                    epicNode.path("title").asText(),
                    epicNode.path("description").asText(),
                    TicketType.EPIC,
                    epicNode.path("storyPoints").asInt(0),
                    null);
            ticketCount++;
            calculatedStoryPoints += epicNode.path("storyPoints").asInt(0);

            Epic epic = new Epic();
            epic.setSprintPlanId(plan.getId());
            epic.setTicketId(epicTicket.getId());
            epic.setDisplayOrder(epicOrder++);
            epic = epicRepository.save(epic);

            int storyOrder = 0;
            for (JsonNode storyNode : epicNode.path("stories")) {
                var storyTicket = ticketService.createTicket(projectId,
                        storyNode.path("title").asText(),
                        storyNode.path("description").asText(),
                        TicketType.STORY,
                        storyNode.path("storyPoints").asInt(0),
                        epicTicket.getDisplayId());
                ticketCount++;

                Story story = new Story();
                story.setEpicId(epic.getId());
                story.setTicketId(storyTicket.getId());
                story.setDisplayOrder(storyOrder++);
                story = storyRepository.save(story);

                int taskOrder = 0;
                for (JsonNode taskNode : storyNode.path("tasks")) {
                    var taskTicket = ticketService.createTicket(projectId,
                            taskNode.path("title").asText(),
                            taskNode.path("description").asText(),
                            TicketType.TASK,
                            taskNode.path("storyPoints").asInt(0),
                            storyTicket.getDisplayId());
                    ticketCount++;

                    Task task = new Task();
                    task.setStoryId(story.getId());
                    task.setTicketId(taskTicket.getId());
                    task.setDisplayOrder(taskOrder++);
                    taskRepository.save(task);
                }
            }
        }

        plan.setTotalStoryPoints(calculatedStoryPoints);
        plan.setTotalTickets(ticketCount);
        sprintPlanRepository.save(plan);

        reviewService.confirm(projectId, PHASE);
        projectService.advancePhase(projectId, ProjectPhase.SPRINT_PLANNING, ProjectPhase.ADR_GENERATION);

        return new ConfirmResponse(projectId.toString(), "ADR_GENERATION", ticketCount, plan.getConfirmedAt());
    }

    // ── Private helpers ──

    private ConfirmedRequirements loadConfirmedRequirements(UUID projectId) {
        RequirementVersion version = requirementVersionRepository
                .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.CONFIRMED)
                .orElseThrow(() -> new ConflictException("PHASE_NOT_READY",
                        "Complete requirements extraction before sprint planning"));

        List<ProjectRequirement> requirements = projectRequirementRepository
                .findByVersionIdOrderByDisplayOrder(version.getId());

        if (requirements.isEmpty()) {
            throw new ConflictException("PHASE_NOT_READY",
                    "No requirements found in confirmed version. Re-run requirements extraction.");
        }

        return new ConfirmedRequirements(version, requirements);
    }

    private void validateAgentOutputStructure(JsonNode agentOutput) {
        if (!agentOutput.has("epics") || !agentOutput.get("epics").isArray()) {
            throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                    "Agent produced an invalid response — missing 'epics' array. Please try again.");
        }
        JsonNode epics = agentOutput.get("epics");
        if (epics.isEmpty()) {
            throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                    "Agent produced an empty backlog — no epics found. Please try again.");
        }
        for (JsonNode epic : epics) {
            if (!epic.has("title") || epic.path("title").asText().isBlank()) {
                throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                        "Agent produced an invalid response — epic missing title. Please try again.");
            }
            if (!epic.has("stories") || !epic.get("stories").isArray()) {
                throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                        "Agent produced an invalid response — epic '" + epic.path("title").asText()
                                + "' missing 'stories' array. Please try again.");
            }
            for (JsonNode story : epic.get("stories")) {
                if (!story.has("title") || story.path("title").asText().isBlank()) {
                    throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                            "Agent produced an invalid response — story missing title. Please try again.");
                }
            }
        }
    }

    private SprintPlanResponse buildResponse(UUID projectId, UUID reviewSessionId, JsonNode parsed) {
        if (!parsed.has("epics") || !parsed.get("epics").isArray()) {
            throw new ValidationException("CLAUDE_INVALID_RESPONSE",
                    "Agent produced an invalid response. Please try again.");
        }

        List<EpicDto> epics = new ArrayList<>();
        double totalHumanHours = 0;
        double totalVibeHours = 0;

        for (JsonNode epicNode : parsed.get("epics")) {
            List<StoryDto> stories = new ArrayList<>();
            double epicHumanHours = 0;
            double epicVibeHours = 0;

            for (JsonNode storyNode : epicNode.path("stories")) {
                List<TaskDto> tasks = new ArrayList<>();
                double storyHumanHours = 0;
                double storyVibeHours = 0;

                for (JsonNode taskNode : storyNode.path("tasks")) {
                    double taskHuman = taskNode.path("humanDevHours").asDouble(0);
                    double taskVibe = taskNode.path("vibeCodingHours").asDouble(0);
                    storyHumanHours += taskHuman;
                    storyVibeHours += taskVibe;
                    tasks.add(new TaskDto(null, taskNode.path("title").asText(),
                            taskNode.path("description").asText(), taskNode.path("storyPoints").asInt(0),
                            taskHuman, taskVibe));
                }
                epicHumanHours += storyHumanHours;
                epicVibeHours += storyVibeHours;
                stories.add(new StoryDto(null, storyNode.path("title").asText(),
                        storyNode.path("description").asText(), storyNode.path("storyPoints").asInt(0),
                        storyHumanHours, storyVibeHours, tasks));
            }
            totalHumanHours += epicHumanHours;
            totalVibeHours += epicVibeHours;
            epics.add(new EpicDto(null, epicNode.path("title").asText(),
                    epicNode.path("description").asText(), epicNode.path("storyPoints").asInt(0),
                    epicHumanHours, epicVibeHours, stories));
        }

        List<String> risks = new ArrayList<>();
        for (JsonNode risk : parsed.path("risks")) {
            risks.add(risk.asText());
        }

        return new SprintPlanResponse(
                projectId.toString(),
                reviewSessionId.toString(),
                epics, risks,
                parsed.path("totalStoryPoints").asInt(0),
                parsed.path("totalTickets").asInt(0),
                totalHumanHours,
                totalVibeHours
        );
    }

    private record ConfirmedRequirements(RequirementVersion version, List<ProjectRequirement> requirements) {}

    public record ConfirmResponse(String projectId, String phase, int confirmedTickets, Instant confirmedAt) {}
}
