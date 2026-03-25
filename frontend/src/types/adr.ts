export interface AdrOptionDto {
  name: string
  pros: string[]
  cons: string[]
  recommended: boolean
}

export interface AdrDto {
  title: string
  context: string
  options: AdrOptionDto[]
  recommendation: string
  reasoning: string
}

export interface TicketUpdateDto {
  ticketDisplayId: string
  addToDescription: string
}

export interface NewTicketDto {
  title: string
  description: string
  type: string
  storyPoints: number
  parentDisplayId: string | null
}

export interface AdrResponse {
  adrs: AdrDto[]
  ticketUpdates: TicketUpdateDto[]
  newTickets: NewTicketDto[]
}

export interface AdrConfirmResponse {
  projectId: string
  phase: string
  adrCount: number
  ticketsUpdated: number
  newTicketsCreated: number
}
