import client from './client'
import type { AdrResponse, AdrConfirmResponse } from '../types/adr'

export const adrApi = {
  get: (projectId: string) =>
    client.get<{ data: AdrResponse | Record<string, never> }>(`/projects/${projectId}/adr`),

  generate: (projectId: string) =>
    client.post<{ data: AdrResponse }>(`/projects/${projectId}/adr/generate`),

  revise: (projectId: string, feedback: string) =>
    client.post<{ data: AdrResponse }>(`/projects/${projectId}/adr/revise`, { feedback }),

  confirm: (projectId: string) =>
    client.post<{ data: AdrConfirmResponse }>(`/projects/${projectId}/adr/confirm`),
}
