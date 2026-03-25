package com.orbitdev.shared.review.service;

import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.review.model.ReviewSession;
import com.orbitdev.shared.review.model.ReviewStatus;
import com.orbitdev.shared.review.repository.ReviewSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class ReviewService {

    private final ReviewSessionRepository reviewSessionRepository;

    public ReviewService(ReviewSessionRepository reviewSessionRepository) {
        this.reviewSessionRepository = reviewSessionRepository;
    }

    @Transactional
    public ReviewSession createReviewSession(UUID projectId, String phase, String agentOutput) {
        ReviewSession session = new ReviewSession();
        session.setProjectId(projectId);
        session.setPhase(phase);
        session.setAgentOutput(agentOutput);
        session.setStatus(ReviewStatus.PENDING_REVIEW);

        Optional<ReviewSession> previous = reviewSessionRepository
                .findTopByProjectIdAndPhaseOrderByIterationDesc(projectId, phase);
        session.setIteration(previous.map(s -> s.getIteration() + 1).orElse(1));

        return reviewSessionRepository.save(session);
    }

    @Transactional
    public ReviewSession submitFeedback(UUID projectId, String phase, String feedback) {
        ReviewSession session = getPendingReview(projectId, phase);
        session.setUserFeedback(feedback);
        session.setStatus(ReviewStatus.REVISION_REQUESTED);
        return reviewSessionRepository.save(session);
    }

    @Transactional
    public ReviewSession confirm(UUID projectId, String phase) {
        ReviewSession session = getPendingReview(projectId, phase);
        session.setStatus(ReviewStatus.CONFIRMED);
        return reviewSessionRepository.save(session);
    }

    public ReviewSession getPendingReview(UUID projectId, String phase) {
        return reviewSessionRepository
                .findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(
                        projectId, phase, ReviewStatus.PENDING_REVIEW)
                .orElseThrow(() -> new ConflictException("REVIEW_NOT_PENDING",
                        "No pending review session for phase: " + phase));
    }

    public Optional<ReviewSession> getLatestReview(UUID projectId, String phase) {
        return reviewSessionRepository
                .findTopByProjectIdAndPhaseOrderByIterationDesc(projectId, phase);
    }
}
