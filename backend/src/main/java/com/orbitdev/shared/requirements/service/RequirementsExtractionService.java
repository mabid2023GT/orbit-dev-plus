package com.orbitdev.shared.requirements.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.exception.ValidationException;
import com.orbitdev.shared.project.model.Project;
import com.orbitdev.shared.project.model.ProjectFile;
import com.orbitdev.shared.project.model.ProjectPhase;
import com.orbitdev.shared.project.repository.ProjectFileRepository;
import com.orbitdev.shared.project.service.ProjectService;
import com.orbitdev.shared.requirements.model.*;
import com.orbitdev.shared.requirements.repository.ProjectRequirementRepository;
import com.orbitdev.shared.requirements.repository.RequirementVersionRepository;
import com.orbitdev.shared.review.model.ReviewSession;
import com.orbitdev.shared.review.model.ReviewStatus;
import com.orbitdev.shared.review.repository.ReviewSessionRepository;
import com.orbitdev.shared.review.service.ReviewService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RequirementsExtractionService {

    private static final Logger log = LoggerFactory.getLogger(RequirementsExtractionService.class);
    private static final String PHASE = "REQUIREMENTS_EXTRACTION";
    private static final int SINGLE_CHUNK_TOKEN_THRESHOLD = 25000;
    private static final int TARGET_CHUNK_WORDS = 12000;
    private static final int OVERLAP_WORDS = 200;

    private final RequirementsAgentService agentService;
    private final RequirementCascadeService cascadeService;
    private final ProjectService projectService;
    private final ReviewService reviewService;
    private final ReviewSessionRepository reviewSessionRepository;
    private final ProjectFileRepository projectFileRepository;
    private final RequirementVersionRepository versionRepository;
    private final ProjectRequirementRepository requirementRepository;
    private final ObjectMapper objectMapper;

    public RequirementsExtractionService(RequirementsAgentService agentService,
                                          RequirementCascadeService cascadeService,
                                          ProjectService projectService,
                                          ReviewService reviewService,
                                          ReviewSessionRepository reviewSessionRepository,
                                          ProjectFileRepository projectFileRepository,
                                          RequirementVersionRepository versionRepository,
                                          ProjectRequirementRepository requirementRepository,
                                          ObjectMapper objectMapper) {
        this.agentService = agentService;
        this.cascadeService = cascadeService;
        this.projectService = projectService;
        this.reviewService = reviewService;
        this.reviewSessionRepository = reviewSessionRepository;
        this.projectFileRepository = projectFileRepository;
        this.versionRepository = versionRepository;
        this.requirementRepository = requirementRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Main extraction flow — calls Claude to process files into structured requirements.
     */
    @Transactional
    public ExtractionResult extractRequirements(UUID projectId) {
        Project project = projectService.getProject(projectId);
        projectService.validatePhase(projectId, ProjectPhase.REQUIREMENTS_EXTRACTION);

        List<ProjectFile> files = projectFileRepository.findByProjectIdOrderByUploadedAtAsc(projectId);
        validateProductInput(project, files);

        // Guard: if a DRAFT version with pending review exists, return it
        Optional<ReviewSession> existingPending = reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(projectId, PHASE, ReviewStatus.PENDING_REVIEW);
        if (existingPending.isPresent()) {
            log.info("Returning existing pending review for project {} — no Claude call", projectId);
            return buildResultFromReviewSession(projectId, existingPending.get());
        }

        // Combine all text
        String combinedText = buildCombinedText(project, files);

        // Estimate tokens and determine chunking
        int totalWords = combinedText.split("\\s+").length;
        int estimatedTokens = (int) (totalWords * 1.5);
        log.info("Project {} — {} words, ~{} estimated tokens", projectId, totalWords, estimatedTokens);

        // Extract requirements
        JsonNode extractedRequirements;
        if (estimatedTokens < SINGLE_CHUNK_TOKEN_THRESHOLD) {
            // Single chunk — one extraction call
            RequirementsAgentService.AgentResult result = agentService.extractFromChunk(
                    combinedText, 1, 1, project.getName());
            extractedRequirements = result.parsed().path("requirements");
        } else {
            // Multiple chunks — split, extract each, merge
            List<String> chunks = splitIntoChunks(combinedText);
            log.info("Project {} — split into {} chunks", projectId, chunks.size());

            List<JsonNode> chunkResults = new ArrayList<>();
            for (int i = 0; i < chunks.size(); i++) {
                RequirementsAgentService.AgentResult result = agentService.extractFromChunk(
                        chunks.get(i), i + 1, chunks.size(), project.getName());
                chunkResults.add(result.parsed());
            }

            // Merge all chunk extractions
            String allExtractionsJson = buildMergeInput(chunkResults);
            RequirementsAgentService.AgentResult mergeResult = agentService.mergeExtractions(
                    allExtractionsJson, project.getName(), project.getDescription());
            extractedRequirements = mergeResult.parsed().path("requirements");
        }

        // Generate file summaries for completeness verification
        String fileSummaries = generateFileSummaries(files, project.getDescription());

        // Verify completeness
        String requirementsJson = extractedRequirements.toString();
        RequirementsAgentService.AgentResult verificationResult =
                agentService.verifyCompleteness(requirementsJson, fileSummaries);
        JsonNode coverageReport = verificationResult.parsed();

        // Create version and store requirements
        int nextVersion = (int) versionRepository.countByProjectId(projectId) + 1;
        RequirementVersion version = new RequirementVersion();
        version.setProjectId(projectId);
        version.setVersion(nextVersion);
        version.setStatus(RequirementVersionStatus.DRAFT);
        version = versionRepository.save(version);

        List<ProjectRequirement> storedRequirements = storeRequirements(version.getId(), extractedRequirements);
        version.setTotalRequirements(storedRequirements.size());
        versionRepository.save(version);

        // Build output JSON for review session
        String agentOutput = buildAgentOutput(storedRequirements, coverageReport);
        ReviewSession session = reviewService.createReviewSession(projectId, PHASE, agentOutput);

        return new ExtractionResult(projectId, version, storedRequirements, coverageReport, session.getId());
    }

    /**
     * Free DB read — returns existing requirements or null.
     */
    @Transactional(readOnly = true)
    public ExtractionResult getExistingRequirements(UUID projectId) {
        projectService.getProject(projectId);

        // Try DRAFT first, then CONFIRMED
        Optional<RequirementVersion> version = versionRepository
                .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.DRAFT);
        if (version.isEmpty()) {
            version = versionRepository
                    .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.CONFIRMED);
        }

        if (version.isEmpty()) {
            return null;
        }

        List<ProjectRequirement> requirements = requirementRepository
                .findByVersionIdOrderByDisplayOrder(version.get().getId());

        // Load coverage report from review session if available
        JsonNode coverageReport = null;
        Optional<ReviewSession> review = reviewSessionRepository
                .findTopByProjectIdAndPhaseOrderByIterationDesc(projectId, PHASE);
        if (review.isPresent()) {
            try {
                JsonNode output = objectMapper.readTree(review.get().getAgentOutput());
                coverageReport = output.path("coverageReport");
                if (coverageReport.isMissingNode()) coverageReport = null;
            } catch (Exception e) {
                log.warn("Could not parse review session for coverage report: {}", e.getMessage());
            }
        }

        return new ExtractionResult(projectId, version.get(), requirements, coverageReport, null);
    }

    /**
     * Revises requirements based on user feedback — Claude API call.
     */
    @Transactional
    public ExtractionResult reviseRequirements(UUID projectId, String feedback) {
        projectService.validatePhase(projectId, ProjectPhase.REQUIREMENTS_EXTRACTION);

        // Find current version (DRAFT preferred, then CONFIRMED)
        Optional<RequirementVersion> currentOpt = versionRepository
                .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.DRAFT);
        if (currentOpt.isEmpty()) {
            currentOpt = versionRepository
                    .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.CONFIRMED);
        }
        if (currentOpt.isEmpty()) {
            throw new ConflictException("REVIEW_NOT_PENDING", "No requirements exist to revise. Run extraction first.");
        }

        RequirementVersion currentVersion = currentOpt.get();
        List<ProjectRequirement> currentRequirements = requirementRepository
                .findByVersionIdOrderByDisplayOrder(currentVersion.getId());
        String currentRequirementsJson = requirementsToJson(currentRequirements);

        // Call revision agent
        RequirementsAgentService.AgentResult result = agentService.reviseRequirements(currentRequirementsJson, feedback);
        JsonNode revisedRequirements = result.parsed().path("requirements");

        RequirementVersion targetVersion;
        if (currentVersion.getStatus() == RequirementVersionStatus.DRAFT) {
            // Update in place — delete old requirements, store revised
            requirementRepository.deleteAll(currentRequirements);
            targetVersion = currentVersion;
        } else {
            // CONFIRMED — create new DRAFT version
            int nextVersionNum = (int) versionRepository.countByProjectId(projectId) + 1;
            targetVersion = new RequirementVersion();
            targetVersion.setProjectId(projectId);
            targetVersion.setVersion(nextVersionNum);
            targetVersion.setStatus(RequirementVersionStatus.DRAFT);
            targetVersion.setParentVersionId(currentVersion.getId());
            targetVersion = versionRepository.save(targetVersion);
        }

        List<ProjectRequirement> storedRequirements = storeRequirements(targetVersion.getId(), revisedRequirements);
        targetVersion.setTotalRequirements(storedRequirements.size());

        // Compute change summary from agent response
        String changeSummary = result.parsed().path("changeSummary").asText(null);
        if (changeSummary != null) {
            targetVersion.setChangeSummary(changeSummary);
        }
        versionRepository.save(targetVersion);

        // Update review session
        reviewService.submitFeedback(projectId, PHASE, feedback);
        String agentOutput = buildAgentOutput(storedRequirements, null);
        ReviewSession session = reviewService.createReviewSession(projectId, PHASE, agentOutput);

        return new ExtractionResult(projectId, targetVersion, storedRequirements, null, session.getId());
    }

    /**
     * Confirms requirements — locks version and advances phase.
     */
    @Transactional
    public ConfirmResult confirmRequirements(UUID projectId) {
        projectService.validatePhase(projectId, ProjectPhase.REQUIREMENTS_EXTRACTION);

        RequirementVersion draft = versionRepository
                .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.DRAFT)
                .orElseThrow(() -> new ConflictException("REVIEW_NOT_PENDING",
                        "No draft requirements to confirm"));

        draft.setStatus(RequirementVersionStatus.CONFIRMED);
        draft.setConfirmedAt(Instant.now());
        long count = requirementRepository.countByVersionId(draft.getId());
        draft.setTotalRequirements((int) count);
        versionRepository.save(draft);

        // If this version supersedes a previous one, mark parent as SUPERSEDED and check cascade
        RequirementCascadeService.CascadeImpactReport cascadeReport = null;
        if (draft.getParentVersionId() != null) {
            versionRepository.findById(draft.getParentVersionId()).ifPresent(parent -> {
                parent.setStatus(RequirementVersionStatus.SUPERSEDED);
                versionRepository.save(parent);
            });
            cascadeReport = cascadeService.checkDownstreamImpact(projectId, draft.getId());
        }

        reviewService.confirm(projectId, PHASE);
        projectService.advancePhase(projectId, ProjectPhase.REQUIREMENTS_EXTRACTION, ProjectPhase.SPRINT_PLANNING);

        return new ConfirmResult(projectId, draft.getVersion(), (int) count, draft.getConfirmedAt(), cascadeReport);
    }

    /**
     * Lists all requirement versions for a project.
     */
    @Transactional(readOnly = true)
    public List<RequirementVersion> listVersions(UUID projectId) {
        projectService.getProject(projectId);
        return versionRepository.findByProjectIdOrderByVersionDesc(projectId);
    }

    /**
     * Gets requirements for a specific version number.
     */
    @Transactional(readOnly = true)
    public ExtractionResult getVersionRequirements(UUID projectId, int versionNumber) {
        projectService.getProject(projectId);
        RequirementVersion version = versionRepository.findByProjectIdOrderByVersionDesc(projectId).stream()
                .filter(v -> v.getVersion() == versionNumber)
                .findFirst()
                .orElseThrow(() -> new com.orbitdev.shared.exception.NotFoundException("NOT_FOUND",
                        "Requirement version " + versionNumber + " not found"));

        List<ProjectRequirement> requirements = requirementRepository
                .findByVersionIdOrderByDisplayOrder(version.getId());

        return new ExtractionResult(projectId, version, requirements, null, null);
    }

    // ── Private helpers ──

    private void validateProductInput(Project project, List<ProjectFile> files) {
        boolean hasDescription = project.getDescription() != null && !project.getDescription().isBlank();
        boolean hasFiles = !files.isEmpty();
        if (!hasDescription && !hasFiles) {
            throw new ValidationException("NO_PRODUCT_INPUT",
                    "No product description provided — add text or upload files before starting.");
        }
    }

    private String buildCombinedText(Project project, List<ProjectFile> files) {
        StringBuilder combined = new StringBuilder();
        if (project.getDescription() != null && !project.getDescription().isBlank()) {
            combined.append("--- Project Description ---\n");
            combined.append(project.getDescription());
            combined.append("\n\n");
        }
        for (ProjectFile file : files) {
            combined.append("--- ").append(file.getFilename()).append(" ---\n");
            combined.append(file.getExtractedText());
            combined.append("\n\n");
        }
        return combined.toString();
    }

    List<String> splitIntoChunks(String text) {
        String[] paragraphs = text.split("\n\n");
        List<String> chunks = new ArrayList<>();
        StringBuilder currentChunk = new StringBuilder();
        int currentWordCount = 0;
        List<String> overlapBuffer = new ArrayList<>();

        for (String paragraph : paragraphs) {
            int paragraphWords = paragraph.split("\\s+").length;

            if (currentWordCount + paragraphWords > TARGET_CHUNK_WORDS && currentWordCount > 0) {
                // Save current chunk
                chunks.add(currentChunk.toString().trim());

                // Start new chunk with overlap from end of previous
                currentChunk = new StringBuilder();
                currentWordCount = 0;
                for (String overlapParagraph : overlapBuffer) {
                    currentChunk.append(overlapParagraph).append("\n\n");
                    currentWordCount += overlapParagraph.split("\\s+").length;
                }
            }

            currentChunk.append(paragraph).append("\n\n");
            currentWordCount += paragraphWords;

            // Track recent paragraphs for overlap
            overlapBuffer.add(paragraph);
            int overlapWords = 0;
            int keepFrom = overlapBuffer.size();
            for (int i = overlapBuffer.size() - 1; i >= 0; i--) {
                overlapWords += overlapBuffer.get(i).split("\\s+").length;
                if (overlapWords >= OVERLAP_WORDS) {
                    keepFrom = i;
                    break;
                }
                keepFrom = i;
            }
            overlapBuffer = new ArrayList<>(overlapBuffer.subList(keepFrom, overlapBuffer.size()));
        }

        // Add remaining text
        if (currentWordCount > 0) {
            chunks.add(currentChunk.toString().trim());
        }

        return chunks;
    }

    private String buildMergeInput(List<JsonNode> chunkResults) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chunkResults.size(); i++) {
            sb.append("--- Extraction from Section ").append(i + 1).append(" ---\n");
            sb.append(chunkResults.get(i).toString());
            sb.append("\n\n");
        }
        return sb.toString();
    }

    private String generateFileSummaries(List<ProjectFile> files, String description) {
        StringBuilder summaries = new StringBuilder();

        if (description != null && !description.isBlank()) {
            summaries.append("Project Description Topics:\n");
            // Extract first 500 chars as topic summary
            String descSummary = description.length() > 500 ? description.substring(0, 500) + "..." : description;
            summaries.append(descSummary).append("\n\n");
        }

        for (ProjectFile file : files) {
            summaries.append("File: ").append(file.getFilename()).append("\n");
            summaries.append("Topics: ");
            // Extract section headings (lines starting with #, or ALL CAPS lines, or short standalone lines)
            String text = file.getExtractedText();
            String[] lines = text.split("\n");
            List<String> headings = new ArrayList<>();
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                if (trimmed.startsWith("#")) {
                    headings.add(trimmed.replaceAll("^#+\\s*", ""));
                } else if (trimmed.length() < 80 && trimmed.equals(trimmed.toUpperCase()) && trimmed.length() > 3) {
                    headings.add(trimmed);
                }
                if (headings.size() >= 30) break;
            }
            summaries.append(String.join(", ", headings));
            summaries.append("\n\n");
        }

        return summaries.toString();
    }

    private List<ProjectRequirement> storeRequirements(UUID versionId, JsonNode requirementsArray) {
        List<ProjectRequirement> stored = new ArrayList<>();
        int order = 0;

        for (JsonNode reqNode : requirementsArray) {
            ProjectRequirement req = new ProjectRequirement();
            req.setVersionId(versionId);
            req.setDisplayOrder(order++);

            String categoryStr = reqNode.path("category").asText("FUNCTIONAL");
            try {
                req.setCategory(RequirementCategory.valueOf(categoryStr));
            } catch (IllegalArgumentException e) {
                req.setCategory(RequirementCategory.FUNCTIONAL);
            }

            req.setTitle(reqNode.path("title").asText("Untitled"));
            req.setDescription(reqNode.path("description").asText(""));

            String priorityStr = reqNode.path("priority").asText("MEDIUM");
            try {
                req.setPriority(RequirementPriority.valueOf(priorityStr));
            } catch (IllegalArgumentException e) {
                req.setPriority(RequirementPriority.MEDIUM);
            }

            req.setSourceReference(reqNode.path("sourceReference").asText(null));

            stored.add(requirementRepository.save(req));
        }

        return stored;
    }

    private String requirementsToJson(List<ProjectRequirement> requirements) {
        try {
            ArrayNode array = objectMapper.createArrayNode();
            for (ProjectRequirement req : requirements) {
                ObjectNode node = array.addObject();
                node.put("category", req.getCategory().name());
                node.put("title", req.getTitle());
                node.put("description", req.getDescription());
                node.put("priority", req.getPriority().name());
                if (req.getSourceReference() != null) {
                    node.put("sourceReference", req.getSourceReference());
                }
            }
            return objectMapper.writeValueAsString(array);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize requirements to JSON", e);
        }
    }

    private String buildAgentOutput(List<ProjectRequirement> requirements, JsonNode coverageReport) {
        try {
            ObjectNode output = objectMapper.createObjectNode();

            ArrayNode reqArray = output.putArray("requirements");
            for (ProjectRequirement req : requirements) {
                ObjectNode node = reqArray.addObject();
                node.put("category", req.getCategory().name());
                node.put("title", req.getTitle());
                node.put("description", req.getDescription());
                node.put("priority", req.getPriority().name());
                if (req.getSourceReference() != null) {
                    node.put("sourceReference", req.getSourceReference());
                }
            }

            if (coverageReport != null) {
                output.set("coverageReport", coverageReport);
            }

            return objectMapper.writeValueAsString(output);
        } catch (Exception e) {
            throw new RuntimeException("Failed to build agent output JSON", e);
        }
    }

    private ExtractionResult buildResultFromReviewSession(UUID projectId, ReviewSession session) {
        try {
            JsonNode output = objectMapper.readTree(session.getAgentOutput());

            // Find the associated version
            Optional<RequirementVersion> version = versionRepository
                    .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.DRAFT);
            if (version.isEmpty()) {
                version = versionRepository
                        .findTopByProjectIdAndStatusOrderByVersionDesc(projectId, RequirementVersionStatus.CONFIRMED);
            }

            List<ProjectRequirement> requirements = version.isPresent()
                    ? requirementRepository.findByVersionIdOrderByDisplayOrder(version.get().getId())
                    : List.of();

            JsonNode coverageReport = output.has("coverageReport") ? output.get("coverageReport") : null;

            return new ExtractionResult(projectId, version.orElse(null), requirements, coverageReport, session.getId());
        } catch (Exception e) {
            log.error("Failed to parse existing review session: {}", e.getMessage());
            return null;
        }
    }

    // ── Result records ──

    public record ExtractionResult(
            UUID projectId,
            RequirementVersion version,
            List<ProjectRequirement> requirements,
            JsonNode coverageReport,
            UUID reviewSessionId
    ) {}

    public record ConfirmResult(
            UUID projectId,
            int versionNumber,
            int totalRequirements,
            Instant confirmedAt,
            RequirementCascadeService.CascadeImpactReport cascadeImpact
    ) {}
}
