import client from './client'
import type { ProjectFile } from '../types/project'

export const fileApi = {
  upload: (projectId: string, files: File[]) => {
    const formData = new FormData()
    files.forEach((file) => formData.append('files', file))
    return client.post<{ data: { projectId: string; uploadedFiles: ProjectFile[]; totalFiles: number } }>(
      `/projects/${projectId}/files`,
      formData,
    )
  },

  list: (projectId: string) =>
    client.get<{ data: ProjectFile[] }>(`/projects/${projectId}/files`),

  delete: (projectId: string, fileId: string) =>
    client.delete(`/projects/${projectId}/files/${fileId}`),

  downloadUrl: (projectId: string, fileId: string) =>
    `/api/projects/${projectId}/files/${fileId}/download`,
}
