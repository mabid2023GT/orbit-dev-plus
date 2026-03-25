import { create } from 'zustand'
import type { Project, ProjectListItem } from '../types/project'

interface ProjectState {
  projects: ProjectListItem[]
  currentProject: Project | null
  loading: boolean
  error: string | null
  setProjects: (projects: ProjectListItem[]) => void
  setCurrentProject: (project: Project | null) => void
  setLoading: (loading: boolean) => void
  setError: (error: string | null) => void
}

export const useProjectStore = create<ProjectState>((set) => ({
  projects: [],
  currentProject: null,
  loading: false,
  error: null,
  setProjects: (projects) => set({ projects }),
  setCurrentProject: (project) => set({ currentProject: project }),
  setLoading: (loading) => set({ loading }),
  setError: (error) => set({ error }),
}))
