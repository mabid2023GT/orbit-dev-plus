import client from './client'
import type { ApiKey, ConnectKeyResponse, ActiveProcessesResponse } from '../types/apiKey'

export const apiKeyApi = {
  connect: (apiKey: string) =>
    client.post<{ data: ConnectKeyResponse }>('/keys/connect', { apiKey }),

  disconnect: (id: number) =>
    client.post<{ data: ApiKey }>(`/keys/${id}/disconnect`),

  reconnect: (id: number) =>
    client.post<{ data: ConnectKeyResponse }>(`/keys/${id}/reconnect`),

  listKeys: () =>
    client.get<{ data: ApiKey[] }>('/keys'),

  getActiveKey: () =>
    client.get<{ data: ApiKey | null }>('/keys/active'),

  getActiveProcesses: () =>
    client.get<{ data: ActiveProcessesResponse }>('/platform/active-processes'),
}
