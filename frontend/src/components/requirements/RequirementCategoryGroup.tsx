import { useState } from 'react'
import type { ProjectRequirement, RequirementCategory } from '../../types/requirement'
import RequirementCard from './RequirementCard'

interface RequirementCategoryGroupProps {
  category: RequirementCategory
  requirements: ProjectRequirement[]
}

const categoryLabels: Record<RequirementCategory, string> = {
  FUNCTIONAL: 'Functional',
  NON_FUNCTIONAL: 'Non-Functional',
  TECHNICAL_CONSTRAINT: 'Technical Constraints',
  INTEGRATION: 'Integrations',
  BUSINESS_RULE: 'Business Rules',
  USER_EXPERIENCE: 'User Experience',
}

export default function RequirementCategoryGroup({ category, requirements }: RequirementCategoryGroupProps) {
  const [expanded, setExpanded] = useState(requirements.length < 5)

  return (
    <div className="mb-4">
      <button
        onClick={() => setExpanded(!expanded)}
        className="flex items-center gap-2 w-full text-left px-3 py-2 rounded-lg hover:bg-gray-50 transition-colors"
      >
        <span className="text-gray-400 text-sm">{expanded ? '▼' : '▶'}</span>
        <h3 className="text-sm font-semibold text-gray-800">
          {categoryLabels[category] || category}
        </h3>
        <span className="text-xs bg-gray-200 text-gray-600 px-2 py-0.5 rounded-full">
          {requirements.length}
        </span>
      </button>

      {expanded && (
        <div className="mt-2 ml-6 space-y-2">
          {requirements.map((req) => (
            <RequirementCard key={req.id} requirement={req} />
          ))}
        </div>
      )}
    </div>
  )
}
