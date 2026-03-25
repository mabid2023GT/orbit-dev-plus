package com.orbitdev.feature.adr.repository;

import com.orbitdev.feature.adr.model.AdrOption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AdrOptionRepository extends JpaRepository<AdrOption, UUID> {
    List<AdrOption> findByAdrIdOrderByDisplayOrderAsc(UUID adrId);
}
