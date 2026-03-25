import client from './client'
import type { DevPlanResponse, EnrichmentProgress, PlanConfirmResponse } from '../types/planner'

export const plannerApi = {
  get: (projectId: string) =>
    client.get<{ data: DevPlanResponse | Record<string, never> }>(`/projects/${projectId}/planner`),

  getProgress: (projectId: string) =>
    client.get<{ data: EnrichmentProgress }>(`/projects/${projectId}/planner/progress`),

  generate: (projectId: string) =>
    client.post<{ data: DevPlanResponse }>(`/projects/${projectId}/planner/generate`),

  revise: (projectId: string, feedback: string) =>
    client.post<{ data: DevPlanResponse }>(`/projects/${projectId}/planner/revise`, { feedback }),

  confirm: (projectId: string) =>
    client.post<{ data: PlanConfirmResponse }>(`/projects/${projectId}/planner/confirm`),
}
