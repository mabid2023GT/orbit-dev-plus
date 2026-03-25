import { useState, useMemo } from 'react'
import TicketTooltip from './TicketTooltip'
import type { QueueEntryDto, TicketDetailDto } from '../../types/planner'

interface QueueListProps {
  queue: QueueEntryDto[]
  criticalPath: string[]
  ticketDetails: Record<string, TicketDetailDto>
}

interface EpicGroup {
  epicDisplayId: string
  epicTitle: string
  tasks: QueueEntryDto[]
  totalPoints: number
}

export default function QueueList({ queue, criticalPath, ticketDetails }: QueueListProps) {
  const criticalSet = new Set(criticalPath)
  const [collapsedEpics, setCollapsedEpics] = useState<Set<string>>(new Set())
  const [searchTerm, setSearchTerm] = useState('')
  const [hoveredTicket, setHoveredTicket] = useState<{ ticket: TicketDetailDto; x: number; y: number } | null>(null)

  // Group tasks by epic
  const epicGroups = useMemo(() => {
    const groups = new Map<string, EpicGroup>()
    const ungrouped: QueueEntryDto[] = []

    for (const entry of queue) {
      const detail = ticketDetails[entry.ticketDisplayId]
      const epicId = detail?.epicDisplayId
      const epicTitle = detail?.epicTitle

      if (epicId && epicTitle) {
        if (!groups.has(epicId)) {
          groups.set(epicId, { epicDisplayId: epicId, epicTitle, tasks: [], totalPoints: 0 })
        }
        const g = groups.get(epicId)!
        g.tasks.push(entry)
        g.totalPoints += detail?.storyPoints ?? 0
      } else {
        ungrouped.push(entry)
      }
    }

    // Order groups by first task position
    const ordered = Array.from(groups.values()).sort(
      (a, b) => (a.tasks[0]?.position ?? 0) - (b.tasks[0]?.position ?? 0)
    )

    if (ungrouped.length > 0) {
      ordered.push({ epicDisplayId: '__other__', epicTitle: 'Other Tasks', tasks: ungrouped, totalPoints: 0 })
    }

    return ordered
  }, [queue, ticketDetails])

  const toggleEpic = (epicId: string) => {
    setCollapsedEpics((prev) => {
      const next = new Set(prev)
      next.has(epicId) ? next.delete(epicId) : next.add(epicId)
      return next
    })
  }

  const allCollapsed = collapsedEpics.size === epicGroups.length
  const toggleAll = () => {
    if (allCollapsed) {
      setCollapsedEpics(new Set())
    } else {
      setCollapsedEpics(new Set(epicGroups.map((g) => g.epicDisplayId)))
    }
  }

  // Filter
  const filteredGroups = useMemo(() => {
    if (!searchTerm.trim()) return epicGroups
    const term = searchTerm.toLowerCase()
    return epicGroups
      .map((g) => ({
        ...g,
        tasks: g.tasks.filter(
          (t) =>
            t.ticketDisplayId.toLowerCase().includes(term) ||
            t.ticketTitle.toLowerCase().includes(term)
        ),
      }))
      .filter((g) => g.tasks.length > 0)
  }, [epicGroups, searchTerm])

  return (
    <div className="space-y-3">
      {/* Header bar */}
      <div className="flex items-center justify-between gap-3">
        <h3 className="text-sm font-semibold text-gray-700">
          Development Queue
          <span className="ml-2 font-normal text-gray-400">
            {queue.length} tasks &middot; {epicGroups.length} epics &middot; Sequential execution
          </span>
        </h3>
        <div className="flex items-center gap-2">
          <input
            type="text"
            placeholder="Search tasks..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="px-3 py-1.5 text-xs border border-gray-200 rounded-lg bg-white focus:outline-none focus:ring-2 focus:ring-blue-200 w-44"
          />
          <button
            onClick={toggleAll}
            className="px-3 py-1.5 text-xs font-medium text-gray-500 border border-gray-200 rounded-lg bg-white hover:bg-gray-50 transition-colors"
          >
            {allCollapsed ? 'Expand All' : 'Collapse All'}
          </button>
        </div>
      </div>

      {/* Epic groups */}
      <div className="space-y-2">
        {filteredGroups.map((group) => {
          const isCollapsed = collapsedEpics.has(group.epicDisplayId)
          const criticalCount = group.tasks.filter((t) => criticalSet.has(t.ticketDisplayId)).length

          return (
            <div key={group.epicDisplayId} className="border border-gray-200 rounded-xl overflow-hidden bg-white">
              {/* Epic header */}
              <button
                onClick={() => toggleEpic(group.epicDisplayId)}
                className="w-full flex items-center gap-3 px-4 py-3 bg-gradient-to-r from-gray-50 to-white hover:from-gray-100 hover:to-gray-50 transition-colors text-left"
              >
                <svg
                  className={`w-4 h-4 text-gray-400 transition-transform duration-200 flex-shrink-0 ${isCollapsed ? '' : 'rotate-90'}`}
                  fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}
                >
                  <path strokeLinecap="round" strokeLinejoin="round" d="M9 5l7 7-7 7" />
                </svg>

                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-xs font-bold text-purple-600">{group.epicDisplayId}</span>
                    <span className="text-sm font-medium text-gray-800 truncate">{group.epicTitle}</span>
                  </div>
                </div>

                <div className="flex items-center gap-2 flex-shrink-0">
                  <span className="px-2 py-0.5 text-[10px] font-semibold bg-gray-100 text-gray-600 rounded-full">
                    {group.tasks.length} tasks
                  </span>
                  {group.totalPoints > 0 && (
                    <span className="px-2 py-0.5 text-[10px] font-semibold bg-indigo-50 text-indigo-600 rounded-full">
                      {group.totalPoints} pts
                    </span>
                  )}
                  {criticalCount > 0 && (
                    <span className="px-2 py-0.5 text-[10px] font-bold bg-orange-100 text-orange-700 rounded-full">
                      {criticalCount} critical
                    </span>
                  )}
                </div>
              </button>

              {/* Task list (collapsible) */}
              {!isCollapsed && (
                <div className="border-t border-gray-100">
                  {group.tasks.map((entry) => {
                    const isCritical = criticalSet.has(entry.ticketDisplayId)
                    const detail = ticketDetails[entry.ticketDisplayId]

                    return (
                      <div
                        key={entry.position}
                        className={`flex items-start gap-3 px-4 py-2.5 border-b border-gray-50 last:border-b-0 transition-colors hover:bg-gray-50 ${
                          isCritical ? 'border-l-[3px] border-l-orange-400' : 'border-l-[3px] border-l-transparent'
                        }`}
                        onMouseEnter={(e) => {
                          if (detail) setHoveredTicket({ ticket: detail, x: e.clientX, y: e.clientY })
                        }}
                        onMouseLeave={() => setHoveredTicket(null)}
                      >
                        {/* Queue position */}
                        <span className={`flex-shrink-0 w-7 h-7 rounded-full text-[10px] font-bold flex items-center justify-center ${
                          isCritical ? 'bg-orange-100 text-orange-700' : 'bg-gray-100 text-gray-500'
                        }`}>
                          {entry.position}
                        </span>

                        <div className="flex-1 min-w-0">
                          <div className="flex items-center gap-2">
                            <span className="font-mono text-xs font-medium text-blue-600">
                              {entry.ticketDisplayId}
                            </span>
                            <span className="text-sm text-gray-800 truncate">{entry.ticketTitle}</span>
                            {isCritical && (
                              <span className="flex-shrink-0 px-1.5 py-0.5 text-[9px] font-bold bg-orange-100 text-orange-700 rounded">
                                CRITICAL
                              </span>
                            )}
                            {detail?.storyPoints != null && (
                              <span className="flex-shrink-0 px-1.5 py-0.5 text-[10px] font-semibold bg-indigo-50 text-indigo-600 rounded-full ml-auto">
                                {detail.storyPoints} pts
                              </span>
                            )}
                          </div>

                          {entry.dependsOn.length > 0 && (
                            <div className="mt-1 flex items-center gap-1 flex-wrap">
                              <span className="text-[10px] text-gray-400">depends on</span>
                              {entry.dependsOn.map((dep) => (
                                <span
                                  key={dep}
                                  className="px-1.5 py-0.5 text-[10px] font-mono bg-gray-100 text-gray-500 rounded"
                                >
                                  {dep}
                                </span>
                              ))}
                            </div>
                          )}
                        </div>
                      </div>
                    )
                  })}
                </div>
              )}
            </div>
          )
        })}
      </div>

      {/* Hover tooltip */}
      {hoveredTicket && (
        <TicketTooltip
          ticket={hoveredTicket.ticket}
          x={hoveredTicket.x}
          y={hoveredTicket.y}
        />
      )}
    </div>
  )
}
