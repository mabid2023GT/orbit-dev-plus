package com.orbitdev.feature.planner.service;

import com.orbitdev.shared.exception.ValidationException;
import com.orbitdev.shared.ticket.model.Ticket;
import com.orbitdev.shared.ticket.model.TicketStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class DependencyGraphService {

    private static final Logger log = LoggerFactory.getLogger(DependencyGraphService.class);

    /**
     * Validates dependency edges: no cycles, no self-deps, all IDs exist.
     * Returns the validated edges or throws with specific error details.
     */
    public List<DependencyEdge> buildAndValidate(List<DependencyEdge> edges, Set<String> validDisplayIds) {
        List<DependencyEdge> validated = new ArrayList<>();

        for (DependencyEdge edge : edges) {
            // Skip self-dependencies
            if (edge.from().equals(edge.to())) {
                log.warn("Skipping self-dependency: {} → {}", edge.from(), edge.to());
                continue;
            }

            // Skip edges with unknown ticket IDs
            if (!validDisplayIds.contains(edge.from())) {
                log.warn("Skipping edge with unknown 'from' ticket: {} → {}", edge.from(), edge.to());
                continue;
            }
            if (!validDisplayIds.contains(edge.to())) {
                log.warn("Skipping edge with unknown 'to' ticket: {} → {}", edge.from(), edge.to());
                continue;
            }

            // Skip duplicates
            boolean duplicate = validated.stream()
                    .anyMatch(e -> e.from().equals(edge.from()) && e.to().equals(edge.to()));
            if (duplicate) continue;

            validated.add(edge);
        }

        // Check for cycles
        detectCycles(validated, validDisplayIds);

        return validated;
    }

    /**
     * Topological sort using Kahn's algorithm.
     * Produces a single strictly sequential queue of TASK-level tickets.
     * Tickets with no dependencies come first; ties broken by display ID number.
     */
    public List<QueueEntry> topologicalSort(List<DependencyEdge> edges, List<Ticket> taskTickets) {
        // Build adjacency list and in-degree map (only for task tickets)
        Set<String> taskDisplayIds = taskTickets.stream()
                .map(Ticket::getDisplayId)
                .collect(Collectors.toSet());

        Map<String, List<String>> adjacency = new HashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, Set<String>> dependsOnMap = new HashMap<>();

        for (String id : taskDisplayIds) {
            adjacency.put(id, new ArrayList<>());
            inDegree.put(id, 0);
            dependsOnMap.put(id, new HashSet<>());
        }

        // Only include edges where both sides are tasks
        for (DependencyEdge edge : edges) {
            if (taskDisplayIds.contains(edge.from()) && taskDisplayIds.contains(edge.to())) {
                // edge.from depends on edge.to (edge.to must be done first)
                adjacency.computeIfAbsent(edge.to(), k -> new ArrayList<>()).add(edge.from());
                inDegree.merge(edge.from(), 1, Integer::sum);
                dependsOnMap.computeIfAbsent(edge.from(), k -> new HashSet<>()).add(edge.to());
            }
        }

        // Kahn's algorithm with priority queue (lower DEV-N number = higher priority for ties)
        PriorityQueue<String> queue = new PriorityQueue<>(Comparator.comparingInt(this::extractTicketNumber));
        for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.add(entry.getKey());
            }
        }

        List<QueueEntry> result = new ArrayList<>();
        int position = 1;

        while (!queue.isEmpty()) {
            String current = queue.poll();

            Set<String> deps = dependsOnMap.getOrDefault(current, Set.of());
            String rationale = deps.isEmpty()
                    ? "No dependencies — can start immediately"
                    : "Depends on: " + String.join(", ", deps);

            result.add(new QueueEntry(position++, current, new ArrayList<>(deps), rationale));

            for (String neighbor : adjacency.getOrDefault(current, List.of())) {
                int newDegree = inDegree.get(neighbor) - 1;
                inDegree.put(neighbor, newDegree);
                if (newDegree == 0) {
                    queue.add(neighbor);
                }
            }
        }

        // Verify all tasks are in the result (should be, since we validated no cycles)
        if (result.size() != taskDisplayIds.size()) {
            Set<String> processed = result.stream().map(QueueEntry::ticketDisplayId).collect(Collectors.toSet());
            Set<String> missing = new HashSet<>(taskDisplayIds);
            missing.removeAll(processed);
            log.error("Topological sort incomplete — {} tasks missing: {}", missing.size(), missing);
            throw new ValidationException("INTERNAL_ERROR",
                    "Dependency graph has unresolvable cycles. Missing tasks: " + missing);
        }

        return result;
    }

    /**
     * Finds the critical path — the longest path through the dependency graph.
     */
    public List<String> findCriticalPath(List<DependencyEdge> edges, List<Ticket> taskTickets) {
        Set<String> taskDisplayIds = taskTickets.stream()
                .map(Ticket::getDisplayId)
                .collect(Collectors.toSet());

        // Build reverse adjacency (who depends on me → I must be done before them)
        Map<String, List<String>> dependsOn = new HashMap<>();
        for (String id : taskDisplayIds) {
            dependsOn.put(id, new ArrayList<>());
        }
        for (DependencyEdge edge : edges) {
            if (taskDisplayIds.contains(edge.from()) && taskDisplayIds.contains(edge.to())) {
                dependsOn.computeIfAbsent(edge.from(), k -> new ArrayList<>()).add(edge.to());
            }
        }

        // Longest path via DFS with memoization
        Map<String, Integer> longestFrom = new HashMap<>();
        Map<String, String> nextOnPath = new HashMap<>();

        for (String id : taskDisplayIds) {
            dfsLongestPath(id, dependsOn, longestFrom, nextOnPath, new HashSet<>());
        }

        // Find the node with the longest path
        String start = null;
        int maxLength = 0;
        for (Map.Entry<String, Integer> entry : longestFrom.entrySet()) {
            if (entry.getValue() > maxLength) {
                maxLength = entry.getValue();
                start = entry.getKey();
            }
        }

        // Reconstruct path
        List<String> criticalPath = new ArrayList<>();
        String current = start;
        while (current != null) {
            criticalPath.add(current);
            current = nextOnPath.get(current);
        }

        return criticalPath;
    }

    /**
     * Evaluates initial ticket statuses based on the queue and dependencies.
     * First ticket → READY, tickets with unmet deps → BLOCKED, others → PENDING.
     */
    public Map<String, TicketStatus> evaluateTicketStatuses(List<QueueEntry> queue) {
        Map<String, TicketStatus> statuses = new LinkedHashMap<>();

        for (int i = 0; i < queue.size(); i++) {
            QueueEntry entry = queue.get(i);
            if (i == 0) {
                statuses.put(entry.ticketDisplayId(), TicketStatus.READY);
            } else if (!entry.dependsOn().isEmpty()) {
                statuses.put(entry.ticketDisplayId(), TicketStatus.BLOCKED);
            } else {
                statuses.put(entry.ticketDisplayId(), TicketStatus.PENDING);
            }
        }

        return statuses;
    }

    // ── Private helpers ──

    private void detectCycles(List<DependencyEdge> edges, Set<String> validIds) {
        Map<String, List<String>> adjacency = new HashMap<>();
        for (String id : validIds) adjacency.put(id, new ArrayList<>());

        for (DependencyEdge edge : edges) {
            adjacency.computeIfAbsent(edge.to(), k -> new ArrayList<>()).add(edge.from());
        }

        Set<String> visited = new HashSet<>();
        Set<String> inStack = new HashSet<>();

        for (String node : validIds) {
            if (!visited.contains(node)) {
                List<String> cyclePath = new ArrayList<>();
                if (hasCycleDfs(node, adjacency, visited, inStack, cyclePath)) {
                    String cycleStr = String.join(" → ", cyclePath);
                    throw new ValidationException("DEPENDENCY_CYCLE",
                            "Circular dependency detected: " + cycleStr);
                }
            }
        }
    }

    private boolean hasCycleDfs(String node, Map<String, List<String>> adjacency,
                                 Set<String> visited, Set<String> inStack, List<String> path) {
        visited.add(node);
        inStack.add(node);
        path.add(node);

        for (String neighbor : adjacency.getOrDefault(node, List.of())) {
            if (!visited.contains(neighbor)) {
                if (hasCycleDfs(neighbor, adjacency, visited, inStack, path)) {
                    return true;
                }
            } else if (inStack.contains(neighbor)) {
                path.add(neighbor);
                return true;
            }
        }

        inStack.remove(node);
        path.remove(path.size() - 1);
        return false;
    }

    private int dfsLongestPath(String node, Map<String, List<String>> dependsOn,
                                Map<String, Integer> memo, Map<String, String> nextOnPath,
                                Set<String> visiting) {
        if (memo.containsKey(node)) return memo.get(node);
        if (visiting.contains(node)) return 0; // cycle guard

        visiting.add(node);
        int maxLen = 0;
        String bestNext = null;

        for (String dep : dependsOn.getOrDefault(node, List.of())) {
            int len = dfsLongestPath(dep, dependsOn, memo, nextOnPath, visiting);
            if (len > maxLen) {
                maxLen = len;
                bestNext = dep;
            }
        }

        visiting.remove(node);
        memo.put(node, maxLen + 1);
        if (bestNext != null) {
            nextOnPath.put(node, bestNext);
        }
        return maxLen + 1;
    }

    private int extractTicketNumber(String displayId) {
        try {
            return Integer.parseInt(displayId.replace("DEV-", ""));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    // ── Records ──

    public record DependencyEdge(String from, String to, String reason) {}

    public record QueueEntry(
            int position,
            String ticketDisplayId,
            List<String> dependsOn,
            String rationale
    ) {}
}
