package com.orbitdev.shared.ticket.controller;

import com.orbitdev.shared.project.service.ProjectService;
import com.orbitdev.shared.ticket.dto.TicketResponse;
import com.orbitdev.shared.ticket.model.Ticket;
import com.orbitdev.shared.ticket.model.TicketStatus;
import com.orbitdev.shared.ticket.model.TicketType;
import com.orbitdev.shared.ticket.service.TicketService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final ProjectService projectService;

    public TicketController(TicketService ticketService, ProjectService projectService) {
        this.ticketService = ticketService;
        this.projectService = projectService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listTickets(
            @PathVariable UUID projectId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type) {

        projectService.getProject(projectId);

        TicketStatus ticketStatus = status != null ? TicketStatus.valueOf(status) : null;
        TicketType ticketType = type != null ? TicketType.valueOf(type) : null;

        List<TicketResponse> tickets = ticketService.listTickets(projectId, ticketStatus, ticketType).stream()
                .map(this::toResponse)
                .toList();

        return ResponseEntity.ok(Map.of("data", tickets));
    }

    @GetMapping("/{displayId}")
    public ResponseEntity<Map<String, Object>> getTicket(
            @PathVariable UUID projectId,
            @PathVariable String displayId) {

        projectService.getProject(projectId);
        Ticket ticket = ticketService.getTicketByDisplayId(projectId, displayId);

        return ResponseEntity.ok(Map.of("data", toResponse(ticket)));
    }

    private TicketResponse toResponse(Ticket ticket) {
        List<String> dependsOn = ticketService.getDependsOnDisplayIds(ticket.getId());
        List<String> blockedBy = ticketService.getBlockedByDisplayIds(ticket.getId());
        return TicketResponse.from(ticket, dependsOn, blockedBy);
    }
}
