package com.orbitdev.shared.ticket.repository;

import com.orbitdev.shared.ticket.model.Ticket;
import com.orbitdev.shared.ticket.model.TicketStatus;
import com.orbitdev.shared.ticket.model.TicketType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    List<Ticket> findByProjectIdOrderByCreatedAtAsc(UUID projectId);

    List<Ticket> findByProjectIdAndStatusOrderByCreatedAtAsc(UUID projectId, TicketStatus status);

    List<Ticket> findByProjectIdAndTypeOrderByCreatedAtAsc(UUID projectId, TicketType type);

    List<Ticket> findByProjectIdAndStatusAndTypeOrderByCreatedAtAsc(UUID projectId, TicketStatus status, TicketType type);

    Optional<Ticket> findByProjectIdAndDisplayId(UUID projectId, String displayId);

    long countByProjectId(UUID projectId);

    long countByStatus(TicketStatus status);

    @Query("SELECT COALESCE(MAX(CAST(SUBSTRING(t.displayId, 5) AS int)), 0) FROM Ticket t WHERE t.projectId = :projectId")
    int findMaxDisplayIdNumber(UUID projectId);
}
