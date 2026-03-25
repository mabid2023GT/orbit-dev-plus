package com.orbitdev.shared.ticket.repository;

import com.orbitdev.shared.ticket.model.TicketDependency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TicketDependencyRepository extends JpaRepository<TicketDependency, UUID> {

    List<TicketDependency> findByTicketId(UUID ticketId);

    List<TicketDependency> findByDependsOnId(UUID dependsOnId);
}
