export type RequirementCategory =
  | 'FUNCTIONAL'
  | 'NON_FUNCTIONAL'
  | 'TECHNICAL_CONSTRAINT'
  | 'INTEGRATION'
  | 'BUSINESS_RULE'
  | 'USER_EXPERIENCE'

export type RequirementPriority = 'HIGH' | 'MEDIUM' | 'LOW'

export type RequirementVersionStatus = 'DRAFT' | 'CONFIRMED' | 'SUPERSEDED'

export type ChangeType = 'UNCHANGED' | 'ADDED' | 'MODIFIED' | 'REMOVED'

export interface ProjectRequirement {
  id: string
  category: RequirementCategory
  title: string
  description: string
  priority: RequirementPriority
  sourceReference?: string
  displayOrder: number
  changeType?: ChangeType
}

export interface RequirementVersion {
  version: number
  status: RequirementVersionStatus
  totalRequirements: number
  confirmedAt: string | null
  createdAt: string | null
  changeSummary?: string
  changeMagnitude?: string
}

export interface CoverageReport {
  totalTopics: number
  coveredTopics: number
  coveragePercentage: number
  gaps: string[]
}

export interface RequirementsResponse {
  version?: RequirementVersion
  requirements: ProjectRequirement[]
  coverageReport?: CoverageReport
  reviewSessionId?: string
}

export interface RequirementConfirmResponse {
  version: number
  totalRequirements: number
  confirmedAt: string
  cascadeImpact?: CascadeImpactReport
}

export interface CascadeImpactReport {
  affectedPhases: AffectedPhase[]
  totalAffectedPhases: number
  overallRecommendation: string
}

export interface AffectedPhase {
  phase: string
  status: string
  changeMagnitude: string
  recommendation: string
  added: number
  removed: number
  modified: number
}
