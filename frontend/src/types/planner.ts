export interface EnrichmentProgress {
  completedEpics: number
  totalEpics: number
  currentEpic: string | null
  status: string
  errorMessage: string | null
}

export interface QueueEntryDto {
  position: number
  ticketDisplayId: string
  ticketTitle: string
  rationale: string
  dependsOn: string[]
}

export interface DependencyEdgeDto {
  from: string
  to: string
  reason: string
}

export interface TicketDetailDto {
  displayId: string
  title: string
  description: string | null
  type: string
  storyPoints: number | null
  humanDevHours: number | null
  vibeCodingHours: number | null
  parentDisplayId: string | null
  parentTitle: string | null
  epicDisplayId: string | null
  epicTitle: string | null
  status: string
  dependsOn: string[]
}

export interface DevPlanResponse {
  queue: QueueEntryDto[]
  dependencyGraph: DependencyEdgeDto[]
  criticalPath: string[]
  ticketDetails: Record<string, TicketDetailDto>
}

export interface PlanConfirmResponse {
  projectId: string
  phase: string
  totalTasksQueued: number
  criticalPathLength: number
}
