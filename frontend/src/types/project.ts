export type ProjectPhase =
  | 'REQUIREMENTS_EXTRACTION'
  | 'SPRINT_PLANNING'
  | 'ADR_GENERATION'
  | 'DEV_PLANNING'
  | 'DEVELOPMENT'
  | 'COMPLETED'

export interface Project {
  id: string
  name: string
  description: string | null
  phase: ProjectPhase
  createdAt: string
  updatedAt: string
}

export interface ProjectListItem {
  id: string
  name: string
  phase: ProjectPhase
  ticketCount: number
  createdAt: string
  updatedAt: string
}

export interface ProjectFile {
  id: string
  filename: string
  contentType: string
  fileSize: number
  extractedTextLength: number
  hasStoredFile: boolean
  uploadedAt: string
}
