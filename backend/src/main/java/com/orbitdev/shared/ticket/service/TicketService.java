package com.orbitdev.shared.ticket.service;

import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.exception.NotFoundException;
import com.orbitdev.shared.ticket.model.Ticket;
import com.orbitdev.shared.ticket.model.TicketDependency;
import com.orbitdev.shared.ticket.model.TicketStatus;
import com.orbitdev.shared.ticket.model.TicketType;
import com.orbitdev.shared.ticket.repository.TicketDependencyRepository;
import com.orbitdev.shared.ticket.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final TicketDependencyRepository ticketDependencyRepository;

    public TicketService(TicketRepository ticketRepository, TicketDependencyRepository ticketDependencyRepository) {
        this.ticketRepository = ticketRepository;
        this.ticketDependencyRepository = ticketDependencyRepository;
    }

    @Transactional
    public Ticket createTicket(UUID projectId, String title, String description, TicketType type,
                               Integer storyPoints, String parentDisplayId) {
        String displayId = generateDisplayId(projectId);

        Ticket ticket = new Ticket();
        ticket.setProjectId(projectId);
        ticket.setDisplayId(displayId);
        ticket.setTitle(title);
        ticket.setDescription(description);
        ticket.setType(type);
        ticket.setStoryPoints(storyPoints);
        ticket.setParentDisplayId(parentDisplayId);

        return ticketRepository.save(ticket);
    }

    public List<Ticket> listTickets(UUID projectId, TicketStatus status, TicketType type) {
        if (status != null && type != null) {
            return ticketRepository.findByProjectIdAndStatusAndTypeOrderByCreatedAtAsc(projectId, status, type);
        } else if (status != null) {
            return ticketRepository.findByProjectIdAndStatusOrderByCreatedAtAsc(projectId, status);
        } else if (type != null) {
            return ticketRepository.findByProjectIdAndTypeOrderByCreatedAtAsc(projectId, type);
        }
        return ticketRepository.findByProjectIdOrderByCreatedAtAsc(projectId);
    }

    public Ticket getTicketByDisplayId(UUID projectId, String displayId) {
        return ticketRepository.findByProjectIdAndDisplayId(projectId, displayId)
                .orElseThrow(() -> new NotFoundException("TICKET_NOT_FOUND",
                        "Ticket not found: " + displayId));
    }

    @Transactional
    public Ticket transitionStatus(UUID ticketId, TicketStatus newStatus) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new NotFoundException("TICKET_NOT_FOUND", "Ticket not found"));

        if (!ticket.getStatus().canTransitionTo(newStatus)) {
            throw new ConflictException("INVALID_STATUS_TRANSITION",
                    "Cannot transition from " + ticket.getStatus() + " to " + newStatus);
        }

        ticket.setStatus(newStatus);
        return ticketRepository.save(ticket);
    }

    public List<String> getDependsOnDisplayIds(UUID ticketId) {
        return ticketDependencyRepository.findByTicketId(ticketId).stream()
                .map(dep -> ticketRepository.findById(dep.getDependsOnId()))
                .filter(java.util.Optional::isPresent)
                .map(opt -> opt.get().getDisplayId())
                .toList();
    }

    public List<String> getBlockedByDisplayIds(UUID ticketId) {
        return ticketDependencyRepository.findByTicketId(ticketId).stream()
                .map(dep -> ticketRepository.findById(dep.getDependsOnId()))
                .filter(java.util.Optional::isPresent)
                .map(java.util.Optional::get)
                .filter(t -> t.getStatus() != TicketStatus.DONE && t.getStatus() != TicketStatus.CANCELED)
                .map(Ticket::getDisplayId)
                .toList();
    }

    @Transactional
    public TicketDependency addDependency(UUID ticketId, UUID dependsOnId) {
        TicketDependency dependency = new TicketDependency();
        dependency.setTicketId(ticketId);
        dependency.setDependsOnId(dependsOnId);
        return ticketDependencyRepository.save(dependency);
    }

    public long countByProject(UUID projectId) {
        return ticketRepository.countByProjectId(projectId);
    }

    private String generateDisplayId(UUID projectId) {
        int nextNumber = ticketRepository.findMaxDisplayIdNumber(projectId) + 1;
        return "DEV-" + nextNumber;
    }
}
