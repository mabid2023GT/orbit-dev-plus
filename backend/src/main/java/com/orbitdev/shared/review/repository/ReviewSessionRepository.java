package com.orbitdev.shared.review.repository;

import com.orbitdev.shared.review.model.ReviewSession;
import com.orbitdev.shared.review.model.ReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReviewSessionRepository extends JpaRepository<ReviewSession, UUID> {

    Optional<ReviewSession> findTopByProjectIdAndPhaseAndStatusOrderByIterationDesc(
            UUID projectId, String phase, ReviewStatus status);

    Optional<ReviewSession> findTopByProjectIdAndPhaseOrderByIterationDesc(
            UUID projectId, String phase);
}
