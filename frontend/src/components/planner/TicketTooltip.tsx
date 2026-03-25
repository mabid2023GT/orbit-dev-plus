import type { TicketDetailDto } from '../../types/planner'

interface TicketTooltipProps {
  ticket: TicketDetailDto
  x: number
  y: number
}

export default function TicketTooltip({ ticket, x, y }: TicketTooltipProps) {
  const clampedX = Math.min(x, window.innerWidth - 360)
  const clampedY = Math.max(y - 10, 8)

  const descriptionPreview = ticket.description
    ? ticket.description.length > 200
      ? ticket.description.slice(0, 200) + '...'
      : ticket.description
    : null

  return (
    <div
      className="fixed z-[9999] pointer-events-none animate-in fade-in duration-150"
      style={{ left: clampedX + 12, top: clampedY }}
    >
      <div className="w-80 bg-white rounded-xl shadow-2xl border border-gray-200 overflow-hidden">
        {/* Header */}
        <div className="px-4 py-3 bg-gradient-to-r from-blue-50 to-indigo-50 border-b border-gray-100">
          <div className="flex items-center justify-between">
            <span className="font-mono text-sm font-bold text-blue-700">{ticket.displayId}</span>
            <div className="flex items-center gap-2">
              {ticket.storyPoints != null && (
                <span className="px-2 py-0.5 text-xs font-semibold bg-indigo-100 text-indigo-700 rounded-full">
                  {ticket.storyPoints} pts
                </span>
              )}
              <span className={`px-2 py-0.5 text-[10px] font-bold rounded-full ${
                ticket.status === 'DONE' ? 'bg-green-100 text-green-700'
                : ticket.status === 'IN_PROGRESS' ? 'bg-blue-100 text-blue-700'
                : ticket.status === 'BLOCKED' ? 'bg-red-100 text-red-700'
                : ticket.status === 'READY' ? 'bg-emerald-100 text-emerald-700'
                : 'bg-gray-100 text-gray-600'
              }`}>
                {ticket.status}
              </span>
            </div>
          </div>
          <p className="text-sm font-medium text-gray-800 mt-1 leading-snug">{ticket.title}</p>
        </div>

        {/* Epic / Story hierarchy */}
        {(ticket.epicTitle || ticket.parentTitle) && (
          <div className="px-4 py-2 border-b border-gray-100 bg-gray-50">
            {ticket.epicTitle && (
              <div className="flex items-center gap-1.5 text-xs text-gray-500">
                <span className="w-1.5 h-1.5 rounded-full bg-purple-400 flex-shrink-0" />
                <span className="font-medium text-purple-700">{ticket.epicDisplayId}</span>
                <span className="truncate">{ticket.epicTitle}</span>
              </div>
            )}
            {ticket.parentTitle && ticket.parentDisplayId !== ticket.epicDisplayId && (
              <div className="flex items-center gap-1.5 text-xs text-gray-500 mt-0.5">
                <span className="w-1.5 h-1.5 rounded-full bg-blue-400 flex-shrink-0" />
                <span className="font-medium text-blue-700">{ticket.parentDisplayId}</span>
                <span className="truncate">{ticket.parentTitle}</span>
              </div>
            )}
          </div>
        )}

        {/* Description */}
        {descriptionPreview && (
          <div className="px-4 py-2 border-b border-gray-100">
            <p className="text-xs text-gray-600 leading-relaxed">{descriptionPreview}</p>
          </div>
        )}

        {/* Footer: estimates + dependencies */}
        <div className="px-4 py-2 space-y-1.5">
          {(ticket.humanDevHours != null || ticket.vibeCodingHours != null) && (
            <div className="flex items-center gap-3 text-xs">
              {ticket.humanDevHours != null && (
                <span className="text-gray-500">
                  <span className="text-gray-400">Dev:</span>{' '}
                  <span className="font-medium text-gray-700">{ticket.humanDevHours}h</span>
                </span>
              )}
              {ticket.vibeCodingHours != null && (
                <span className="text-gray-500">
                  <span className="text-gray-400">Vibe:</span>{' '}
                  <span className="font-medium text-green-700">{ticket.vibeCodingHours}h</span>
                </span>
              )}
            </div>
          )}
          {ticket.dependsOn.length > 0 && (
            <div className="flex items-center gap-1 flex-wrap">
              <span className="text-[10px] text-gray-400">Depends on:</span>
              {ticket.dependsOn.map((dep) => (
                <span
                  key={dep}
                  className="px-1.5 py-0.5 text-[10px] font-mono font-medium bg-gray-100 text-gray-600 rounded"
                >
                  {dep}
                </span>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
