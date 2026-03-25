package com.orbitdev.feature.adr.repository;

import com.orbitdev.feature.adr.model.ArchitectureDecisionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AdrRepository extends JpaRepository<ArchitectureDecisionRecord, UUID> {
    List<ArchitectureDecisionRecord> findByProjectIdOrderByDisplayOrderAsc(UUID projectId);
}
