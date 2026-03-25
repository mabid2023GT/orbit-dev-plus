import client from './client'
import type { SprintPlanResponse, SprintConfirmResponse } from '../types/sprint'

export const sprintApi = {
  get: (projectId: string) =>
    client.get<{ data: SprintPlanResponse | Record<string, never> }>(`/projects/${projectId}/sprint`),

  generate: (projectId: string) =>
    client.post<{ data: SprintPlanResponse }>(`/projects/${projectId}/sprint/generate`),

  revise: (projectId: string, feedback: string) =>
    client.post<{ data: SprintPlanResponse }>(`/projects/${projectId}/sprint/revise`, { feedback }),

  confirm: (projectId: string) =>
    client.post<{ data: SprintConfirmResponse }>(`/projects/${projectId}/sprint/confirm`),
}
