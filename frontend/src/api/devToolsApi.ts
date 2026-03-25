import client from './client'

export const devToolsApi = {
  getClaudeToggle: () =>
    client.get<{ enabled: boolean }>('/dev/claude-toggle'),

  setClaudeToggle: (enabled: boolean) =>
    client.post<{ enabled: boolean }>('/dev/claude-toggle', { enabled }),
}
