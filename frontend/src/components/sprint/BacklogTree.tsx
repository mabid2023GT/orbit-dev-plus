import { useState } from 'react'
import type { SprintEpicDto } from '../../types/sprint'
import EstimateTag from './EstimateTag'
import { formatHours } from '../../utils/formatEstimate'

interface BacklogTreeProps {
  epics: SprintEpicDto[]
}

export default function BacklogTree({ epics }: BacklogTreeProps) {
  return (
    <div className="space-y-4">
      {epics.map((epic, i) => (
        <EpicNode key={i} epic={epic} />
      ))}
    </div>
  )
}

function EpicNode({ epic }: { epic: SprintEpicDto }) {
  const [open, setOpen] = useState(true)
  const hasTime = (epic.humanDevHours && epic.humanDevHours > 0) || (epic.vibeCodingHours && epic.vibeCodingHours > 0)

  return (
    <div className="border border-gray-200 rounded-lg bg-white">
      <button
        onClick={() => setOpen(!open)}
        className="w-full flex items-center justify-between p-4 text-left hover:bg-gray-50 transition-colors"
      >
        <div className="flex items-center gap-3 min-w-0 flex-1">
          <span className="text-gray-400 text-sm flex-shrink-0">{open ? '▼' : '▶'}</span>
          <div className="min-w-0">
            <span className="font-semibold text-gray-900">{epic.title}</span>
            {epic.description && (
              <p className="text-sm text-gray-500 mt-0.5">{epic.description}</p>
            )}
          </div>
        </div>
        <div className="flex items-center gap-2 flex-shrink-0 ml-3">
          <EstimateTag points={epic.storyPoints} />
          {hasTime && (
            <span className="text-xs text-gray-400 whitespace-nowrap">
              {epic.humanDevHours && epic.humanDevHours > 0 ? `👤 ${formatHours(epic.humanDevHours)}` : ''}
              {epic.humanDevHours && epic.vibeCodingHours && epic.humanDevHours > 0 && epic.vibeCodingHours > 0 ? '  ' : ''}
              {epic.vibeCodingHours && epic.vibeCodingHours > 0 ? `⚡ ${formatHours(epic.vibeCodingHours)}` : ''}
            </span>
          )}
        </div>
      </button>

      {open && (
        <div className="border-t border-gray-100 pl-8 pr-4 pb-4">
          {epic.stories.map((story, j) => (
            <StoryNode key={j} story={story} />
          ))}
        </div>
      )}
    </div>
  )
}

function StoryNode({ story }: { story: SprintEpicDto['stories'][0] }) {
  const [open, setOpen] = useState(false)

  return (
    <div className="mt-3">
      <button
        onClick={() => setOpen(!open)}
        className="w-full flex items-center justify-between py-2 text-left"
      >
        <div className="flex items-center gap-3 min-w-0 flex-1">
          <span className="text-gray-400 text-xs flex-shrink-0">{open ? '▼' : '▶'}</span>
          <div className="min-w-0">
            <span className="text-sm font-medium text-gray-800">{story.title}</span>
            {story.description && (
              <p className="text-xs text-gray-500 mt-0.5">{story.description}</p>
            )}
          </div>
        </div>
        <EstimateTag
          points={story.storyPoints}
          humanDevHours={story.humanDevHours}
          vibeCodingHours={story.vibeCodingHours}
        />
      </button>

      {open && (
        <div className="pl-8 mt-1 space-y-1.5">
          {story.tasks.map((task, k) => (
            <div key={k} className="flex items-center justify-between py-1.5 pl-2 border-l-2 border-gray-200">
              <div className="min-w-0 flex-1">
                <span className="text-sm text-gray-700">{task.title}</span>
                {task.description && (
                  <p className="text-xs text-gray-400 mt-0.5">{task.description}</p>
                )}
              </div>
              <EstimateTag
                points={task.storyPoints}
                humanDevHours={task.humanDevHours}
                vibeCodingHours={task.vibeCodingHours}
              />
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
