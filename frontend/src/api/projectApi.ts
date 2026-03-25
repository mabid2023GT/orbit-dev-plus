import client from './client'
import type { Project, ProjectListItem, ProjectFile } from '../types/project'

export const projectApi = {
  create: (name: string, description?: string) =>
    client.post<{ data: Project }>('/projects', { name, description }),

  list: () =>
    client.get<{ data: ProjectListItem[] }>('/projects'),

  get: (projectId: string) =>
    client.get<{ data: Project }>(`/projects/${projectId}`),

  delete: (projectId: string) =>
    client.delete(`/projects/${projectId}`),

  stats: () =>
    client.get<{ data: { deletedProjects: number } }>('/projects/stats'),

  uploadFiles: (projectId: string, files: File[]) => {
    const formData = new FormData()
    files.forEach((file) => formData.append('files', file))
    return client.post<{ data: { projectId: string; uploadedFiles: ProjectFile[]; totalFiles: number } }>(
      `/projects/${projectId}/files`,
      formData,
    )
  },

  listFiles: (projectId: string) =>
    client.get<{ data: ProjectFile[] }>(`/projects/${projectId}/files`),

  deleteFile: (projectId: string, fileId: string) =>
    client.delete(`/projects/${projectId}/files/${fileId}`),
}
