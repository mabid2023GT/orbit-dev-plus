export type TicketStatus =
  | 'PENDING'
  | 'BLOCKED'
  | 'READY'
  | 'IN_PROGRESS'
  | 'IN_REVIEW'
  | 'DONE'
  | 'CANCELED'
  | 'FAILED'

export type TicketType = 'EPIC' | 'STORY' | 'TASK'

export interface Ticket {
  displayId: string
  title: string
  description: string | null
  type: TicketType
  status: TicketStatus
  storyPoints: number | null
  parentDisplayId: string | null
  dependsOn: string[]
  blockedBy: string[]
  queuePosition: number | null
  createdAt: string
  updatedAt: string
}
