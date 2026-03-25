import type { ProjectPhase } from '../types/project'

export const phaseOrder: ProjectPhase[] = [
  'REQUIREMENTS_EXTRACTION',
  'SPRINT_PLANNING',
  'ADR_GENERATION',
  'DEV_PLANNING',
  'DEVELOPMENT',
]

const phaseRoutes: Record<string, string> = {
  REQUIREMENTS_EXTRACTION: 'requirements',
  SPRINT_PLANNING: 'sprint',
  ADR_GENERATION: 'adr',
  DEV_PLANNING: 'planner',
  DEVELOPMENT: 'dev-agent',
}

export function getPhaseRoute(projectId: string, phase: ProjectPhase): string {
  return `/projects/${projectId}/${phaseRoutes[phase] ?? 'requirements'}`
}

export function isPhaseCompleted(projectPhase: ProjectPhase, pagePhase: ProjectPhase): boolean {
  if (projectPhase === 'COMPLETED') return true
  const projectIndex = phaseOrder.indexOf(projectPhase)
  const pageIndex = phaseOrder.indexOf(pagePhase)
  return projectIndex > pageIndex
}

export function isPhaseFuture(projectPhase: ProjectPhase, pagePhase: ProjectPhase): boolean {
  if (projectPhase === 'COMPLETED') return false
  const projectIndex = phaseOrder.indexOf(projectPhase)
  const pageIndex = phaseOrder.indexOf(pagePhase)
  return pageIndex > projectIndex
}
