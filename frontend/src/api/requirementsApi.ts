import client from './client'
import type { RequirementsResponse, RequirementConfirmResponse, RequirementVersion } from '../types/requirement'

export const requirementsApi = {
  get: (projectId: string) =>
    client.get<{ data: RequirementsResponse | Record<string, never> }>(`/projects/${projectId}/requirements`),

  extract: (projectId: string) =>
    client.post<{ data: RequirementsResponse }>(`/projects/${projectId}/requirements/extract`),

  revise: (projectId: string, feedback: string) =>
    client.post<{ data: RequirementsResponse }>(`/projects/${projectId}/requirements/revise`, { feedback }),

  confirm: (projectId: string) =>
    client.post<{ data: RequirementConfirmResponse }>(`/projects/${projectId}/requirements/confirm`),

  listVersions: (projectId: string) =>
    client.get<{ data: RequirementVersion[] }>(`/projects/${projectId}/requirements/versions`),

  getVersion: (projectId: string, versionNumber: number) =>
    client.get<{ data: RequirementsResponse }>(`/projects/${projectId}/requirements/versions/${versionNumber}`),
}
