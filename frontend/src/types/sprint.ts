export interface SprintTaskDto {
  displayId: string | null
  title: string
  description: string
  storyPoints: number
  humanDevHours?: number
  vibeCodingHours?: number
}

export interface SprintStoryDto {
  displayId: string | null
  title: string
  description: string
  storyPoints: number
  humanDevHours?: number
  vibeCodingHours?: number
  tasks: SprintTaskDto[]
}

export interface SprintEpicDto {
  displayId: string | null
  title: string
  description: string
  storyPoints: number
  humanDevHours?: number
  vibeCodingHours?: number
  stories: SprintStoryDto[]
}

export interface SprintPlanResponse {
  projectId: string
  reviewSessionId: string
  epics: SprintEpicDto[]
  risks: string[]
  totalStoryPoints: number
  totalTickets: number
  totalHumanDevHours?: number
  totalVibeCodingHours?: number
}

export interface SprintConfirmResponse {
  projectId: string
  phase: string
  confirmedTickets: number
  confirmedAt: string
}
