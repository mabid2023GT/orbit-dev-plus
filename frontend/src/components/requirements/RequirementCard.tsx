import type { ProjectRequirement, ChangeType } from '../../types/requirement'

const categoryColors: Record<string, string> = {
  FUNCTIONAL: 'bg-blue-100 text-blue-700',
  NON_FUNCTIONAL: 'bg-purple-100 text-purple-700',
  TECHNICAL_CONSTRAINT: 'bg-orange-100 text-orange-700',
  INTEGRATION: 'bg-green-100 text-green-700',
  BUSINESS_RULE: 'bg-red-100 text-red-700',
  USER_EXPERIENCE: 'bg-pink-100 text-pink-700',
}

const priorityColors: Record<string, string> = {
  HIGH: 'bg-red-100 text-red-700',
  MEDIUM: 'bg-yellow-100 text-yellow-700',
  LOW: 'bg-gray-100 text-gray-500',
}

const changeBorders: Record<ChangeType, string> = {
  UNCHANGED: '',
  ADDED: 'border-l-4 border-l-green-500 bg-green-50',
  MODIFIED: 'border-l-4 border-l-yellow-500 bg-yellow-50',
  REMOVED: 'border-l-4 border-l-red-500 bg-red-50 opacity-60',
}

interface RequirementCardProps {
  requirement: ProjectRequirement
}

export default function RequirementCard({ requirement }: RequirementCardProps) {
  const changeStyle = requirement.changeType ? changeBorders[requirement.changeType] : ''
  const isRemoved = requirement.changeType === 'REMOVED'

  return (
    <div className={`p-4 rounded-lg border border-gray-200 ${changeStyle}`}>
      <div className="flex items-center gap-2 mb-2">
        <span className={`px-2 py-0.5 text-xs font-medium rounded-full ${categoryColors[requirement.category] || 'bg-gray-100 text-gray-600'}`}>
          {requirement.category.replace('_', ' ')}
        </span>
        <span className={`px-2 py-0.5 text-xs font-medium rounded-full ${priorityColors[requirement.priority] || 'bg-gray-100'}`}>
          {requirement.priority}
        </span>
        {requirement.changeType && requirement.changeType !== 'UNCHANGED' && (
          <span className="px-2 py-0.5 text-xs font-medium rounded-full bg-gray-200 text-gray-600">
            {requirement.changeType}
          </span>
        )}
      </div>

      <h4 className={`font-semibold text-sm text-gray-900 ${isRemoved ? 'line-through' : ''}`}>
        {requirement.title}
      </h4>
      <p className={`text-sm text-gray-600 mt-1 ${isRemoved ? 'line-through' : ''}`}>
        {requirement.description}
      </p>

      {requirement.sourceReference && (
        <p className="text-xs text-gray-400 mt-2">
          From: {requirement.sourceReference}
        </p>
      )}
    </div>
  )
}
