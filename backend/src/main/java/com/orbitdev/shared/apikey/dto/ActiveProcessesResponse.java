package com.orbitdev.shared.apikey.dto;

public record ActiveProcessesResponse(
        boolean hasActiveProcesses,
        Details details,
        String message
) {

    public record Details(
            long activeAgentRuns,
            long inProgressTickets,
            long activePhaseGenerations
    ) {
    }

    public static ActiveProcessesResponse none() {
        return new ActiveProcessesResponse(false, new Details(0, 0, 0), null);
    }

    public static ActiveProcessesResponse active(long agentRuns, long inProgressTickets,
                                                  long phaseGenerations, String message) {
        return new ActiveProcessesResponse(true,
                new Details(agentRuns, inProgressTickets, phaseGenerations), message);
    }
}
