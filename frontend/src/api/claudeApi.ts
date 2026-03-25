import client from './client'

export interface ValidationCheck {
  step: number
  name: string
  passed: boolean
  message: string
}

export interface ValidationResult {
  validated: boolean
  model: string
  checks: ValidationCheck[]
}

export interface ClaudeStatus {
  connected: boolean
  validated: boolean
  model: string
  validatedAt: string
}

export const claudeApi = {
  validate: (apiKey: string) =>
    client.post<{ data: ValidationResult }>('/claude/validate', { apiKey }),

  getStatus: () =>
    client.get<{ data: ClaudeStatus }>('/claude/status'),
}
