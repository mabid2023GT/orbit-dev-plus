export type ApiKeyStatus = 'ACTIVE' | 'DISCONNECTED' | 'REVOKED'

export interface ApiKey {
  id: number
  provider: string
  keyHint: string
  status: ApiKeyStatus
  connectedAt: string
  firstUsedAt: string | null
  disconnectedAt: string | null
}

export interface ConnectKeyResponse {
  key: ApiKey
  validationResult: {
    validated: boolean
    model: string
    checks: ValidationCheck[]
  }
}

export interface ValidationCheck {
  step: number
  name: string
  passed: boolean
  message: string
}

export interface ActiveProcessesResponse {
  hasActiveProcesses: boolean
  details: {
    activeAgentRuns: number
    inProgressTickets: number
    activePhaseGenerations: number
  }
  message: string | null
}
