package com.orbitdev.shared.requirements.service;

import com.orbitdev.feature.sprint.model.SprintPlan;
import com.orbitdev.feature.sprint.repository.SprintPlanRepository;
import com.orbitdev.shared.requirements.model.ChangeMagnitude;
import com.orbitdev.shared.requirements.model.ProjectRequirement;
import com.orbitdev.shared.requirements.model.RequirementVersion;
import com.orbitdev.shared.requirements.repository.ProjectRequirementRepository;
import com.orbitdev.shared.requirements.repository.RequirementVersionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class RequirementCascadeService {

    private static final Logger log = LoggerFactory.getLogger(RequirementCascadeService.class);

    private final ProjectRequirementRepository requirementRepository;
    private final RequirementVersionRepository versionRepository;
    private final SprintPlanRepository sprintPlanRepository;

    public RequirementCascadeService(ProjectRequirementRepository requirementRepository,
                                      RequirementVersionRepository versionRepository,
                                      SprintPlanRepository sprintPlanRepository) {
        this.requirementRepository = requirementRepository;
        this.versionRepository = versionRepository;
        this.sprintPlanRepository = sprintPlanRepository;
    }

    /**
     * Computes a structured diff between two requirement versions.
     */
    public RequirementDiff computeDiff(UUID oldVersionId, UUID newVersionId) {
        List<ProjectRequirement> oldReqs = requirementRepository.findByVersionIdOrderByDisplayOrder(oldVersionId);
        List<ProjectRequirement> newReqs = requirementRepository.findByVersionIdOrderByDisplayOrder(newVersionId);

        Map<String, ProjectRequirement> oldByTitle = oldReqs.stream()
                .collect(Collectors.toMap(r -> normalizeTitle(r.getTitle()), r -> r, (a, b) -> a));
        Map<String, ProjectRequirement> newByTitle = newReqs.stream()
                .collect(Collectors.toMap(r -> normalizeTitle(r.getTitle()), r -> r, (a, b) -> a));

        List<ProjectRequirement> added = new ArrayList<>();
        List<ProjectRequirement> removed = new ArrayList<>();
        List<ModifiedRequirement> modified = new ArrayList<>();
        List<ProjectRequirement> unchanged = new ArrayList<>();

        // Find added and modified
        for (Map.Entry<String, ProjectRequirement> entry : newByTitle.entrySet()) {
            ProjectRequirement oldReq = oldByTitle.get(entry.getKey());
            if (oldReq == null) {
                added.add(entry.getValue());
            } else {
                // Check if description changed significantly
                if (isSignificantChange(oldReq.getDescription(), entry.getValue().getDescription())) {
                    modified.add(new ModifiedRequirement(oldReq, entry.getValue()));
                } else {
                    unchanged.add(entry.getValue());
                }
            }
        }

        // Find removed
        for (Map.Entry<String, ProjectRequirement> entry : oldByTitle.entrySet()) {
            if (!newByTitle.containsKey(entry.getKey())) {
                removed.add(entry.getValue());
            }
        }

        int changedCount = added.size() + removed.size() + modified.size();
        int totalOld = oldReqs.size();
        int changePercentage = totalOld > 0 ? (changedCount * 100) / totalOld : 100;

        ChangeMagnitude magnitude;
        if (changePercentage < 10) {
            magnitude = ChangeMagnitude.MINOR;
        } else if (changePercentage <= 30) {
            magnitude = ChangeMagnitude.MODERATE;
        } else {
            magnitude = ChangeMagnitude.MAJOR;
        }

        return new RequirementDiff(added, removed, modified, unchanged,
                magnitude, changePercentage, totalOld, newReqs.size());
    }

    /**
     * Checks which downstream phases are affected by a requirement version change.
     * Flags outdated sprint plans.
     */
    @Transactional
    public CascadeImpactReport checkDownstreamImpact(UUID projectId, UUID newVersionId) {
        // Find the parent version to diff against
        Optional<RequirementVersion> newVersion = versionRepository.findById(newVersionId);
        if (newVersion.isEmpty() || newVersion.get().getParentVersionId() == null) {
            return CascadeImpactReport.noImpact();
        }

        UUID oldVersionId = newVersion.get().getParentVersionId();
        RequirementDiff diff = computeDiff(oldVersionId, newVersionId);

        List<AffectedPhase> affectedPhases = new ArrayList<>();

        // Check sprint plan
        Optional<SprintPlan> sprintPlan = sprintPlanRepository.findByProjectId(projectId);
        if (sprintPlan.isPresent()) {
            SprintPlan plan = sprintPlan.get();
            boolean isOutdated = plan.getRequirementVersionId() == null
                    || !plan.getRequirementVersionId().equals(newVersionId);

            if (isOutdated) {
                plan.setOutdated(true);
                sprintPlanRepository.save(plan);

                String recommendation = diff.changeMagnitude() == ChangeMagnitude.MAJOR
                        ? "REGENERATE" : "REVISE";

                affectedPhases.add(new AffectedPhase(
                        "SPRINT_PLANNING", "OUTDATED", diff.changeMagnitude(),
                        recommendation, diff.added().size(), diff.removed().size(), diff.modified().size()));

                log.info("Sprint plan for project {} flagged as OUTDATED ({}% change, {})",
                        projectId, diff.changePercentage(), diff.changeMagnitude());
            }
        }

        String overallRecommendation = affectedPhases.isEmpty() ? "NONE"
                : (diff.changeMagnitude() == ChangeMagnitude.MAJOR ? "REGENERATE" : "REVISE");

        return new CascadeImpactReport(affectedPhases, affectedPhases.size(), overallRecommendation);
    }

    /**
     * Returns the current status of each downstream phase relative to requirements.
     */
    @Transactional(readOnly = true)
    public Map<String, String> getPhaseStatus(UUID projectId) {
        Map<String, String> status = new LinkedHashMap<>();

        Optional<SprintPlan> sprintPlan = sprintPlanRepository.findByProjectId(projectId);
        if (sprintPlan.isEmpty()) {
            status.put("SPRINT_PLANNING", "NOT_STARTED");
        } else if (sprintPlan.get().isOutdated()) {
            status.put("SPRINT_PLANNING", "OUTDATED");
        } else {
            status.put("SPRINT_PLANNING", "CURRENT");
        }

        // ADRs and dev plan are indirectly outdated if sprint plan is outdated
        // These will be checked properly when those phases are implemented
        String sprintStatus = status.get("SPRINT_PLANNING");
        status.put("ADR_GENERATION", "OUTDATED".equals(sprintStatus) ? "OUTDATED" : "NOT_STARTED");
        status.put("DEV_PLANNING", "OUTDATED".equals(sprintStatus) ? "OUTDATED" : "NOT_STARTED");

        return status;
    }

    private String normalizeTitle(String title) {
        return title.toLowerCase().trim().replaceAll("\\s+", " ");
    }

    private boolean isSignificantChange(String oldDesc, String newDesc) {
        if (oldDesc == null && newDesc == null) return false;
        if (oldDesc == null || newDesc == null) return true;
        // Simple check: if edit distance > 10% of length, consider it significant
        int maxLen = Math.max(oldDesc.length(), newDesc.length());
        if (maxLen == 0) return false;
        int distance = levenshteinDistance(oldDesc, newDesc);
        return (distance * 100 / maxLen) > 10;
    }

    private int levenshteinDistance(String a, String b) {
        // Optimized for long strings: truncate to first 500 chars for comparison
        if (a.length() > 500) a = a.substring(0, 500);
        if (b.length() > 500) b = b.substring(0, 500);

        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost);
            }
        }
        return dp[a.length()][b.length()];
    }

    // ── Result records ──

    public record RequirementDiff(
            List<ProjectRequirement> added,
            List<ProjectRequirement> removed,
            List<ModifiedRequirement> modified,
            List<ProjectRequirement> unchanged,
            ChangeMagnitude changeMagnitude,
            int changePercentage,
            int totalOld,
            int totalNew
    ) {}

    public record ModifiedRequirement(
            ProjectRequirement oldRequirement,
            ProjectRequirement newRequirement
    ) {}

    public record AffectedPhase(
            String phase,
            String status,
            ChangeMagnitude changeMagnitude,
            String recommendation,
            int added,
            int removed,
            int modified
    ) {}

    public record CascadeImpactReport(
            List<AffectedPhase> affectedPhases,
            int totalAffectedPhases,
            String overallRecommendation
    ) {
        public static CascadeImpactReport noImpact() {
            return new CascadeImpactReport(List.of(), 0, "NONE");
        }
    }
}
