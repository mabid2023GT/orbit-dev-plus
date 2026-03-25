package com.orbitdev.shared.apikey.service;

import com.orbitdev.shared.apikey.dto.ActiveProcessesResponse;
import com.orbitdev.shared.ticket.model.TicketStatus;
import com.orbitdev.shared.ticket.repository.TicketRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

@Service
public class PlatformStatusService {

    private final TicketRepository ticketRepository;
    private final EntityManager entityManager;

    public PlatformStatusService(TicketRepository ticketRepository, EntityManager entityManager) {
        this.ticketRepository = ticketRepository;
        this.entityManager = entityManager;
    }

    public ActiveProcessesResponse checkActiveProcesses() {
        long activeAgentRuns = countActiveAgentRuns();
        long inProgressTickets = countInProgressTickets();
        long activePhaseGenerations = 0; // Phase 1-3 generations are synchronous request-response; no long-lived flag to check yet

        if (activeAgentRuns == 0 && inProgressTickets == 0 && activePhaseGenerations == 0) {
            return ActiveProcessesResponse.none();
        }

        String message = buildMessage(activeAgentRuns, inProgressTickets);
        return ActiveProcessesResponse.active(activeAgentRuns, inProgressTickets, activePhaseGenerations, message);
    }

    public boolean hasActiveProcesses() {
        return countActiveAgentRuns() > 0 || countInProgressTickets() > 0;
    }

    private long countActiveAgentRuns() {
        return ((Number) entityManager
                .createNativeQuery("SELECT COUNT(*) FROM agent_run WHERE status = 'RUNNING'")
                .getSingleResult()).longValue();
    }

    private long countInProgressTickets() {
        return ticketRepository.countByStatus(TicketStatus.IN_PROGRESS);
    }

    private String buildMessage(long agentRuns, long inProgressTickets) {
        if (inProgressTickets > 0) {
            return "Pipeline is running for " + inProgressTickets + " ticket(s)";
        }
        if (agentRuns > 0) {
            return "Agent run in progress";
        }
        return null;
    }
}
