import type { EnrichmentProgress as EnrichmentProgressType } from '../../types/planner'

interface EnrichmentProgressProps {
  progress: EnrichmentProgressType
}

export default function EnrichmentProgress({ progress }: EnrichmentProgressProps) {
  const { completedEpics, totalEpics, currentEpic, status, errorMessage } = progress
  const percentage = totalEpics > 0 ? Math.round((completedEpics / totalEpics) * 100) : 0

  if (status === 'FAILED') {
    return (
      <div className="bg-white rounded-xl border border-red-200 p-6">
        <h3 className="text-sm font-semibold text-red-700 mb-2">Enrichment failed</h3>
        <p className="text-sm text-gray-600">{errorMessage || 'An unexpected error occurred during enrichment.'}</p>
        {completedEpics > 0 && (
          <p className="text-xs text-gray-400 mt-2">
            {completedEpics} of {totalEpics} epics were enriched before the failure.
          </p>
        )}
      </div>
    )
  }

  return (
    <div className="bg-white rounded-xl border border-gray-200 p-6">
      <h3 className="text-sm font-semibold text-gray-700 mb-4">
        Enriching tickets with architecture context...
      </h3>

      {/* Progress bar */}
      <div className="mb-4">
        <div className="flex items-center justify-between text-xs text-gray-500 mb-1">
          <span>Progress: {completedEpics} / {totalEpics} epics</span>
          <span>{percentage}%</span>
        </div>
        <div className="w-full h-2 bg-gray-100 rounded-full overflow-hidden">
          <div
            className="h-full bg-blue-600 rounded-full transition-all duration-500"
            style={{ width: `${percentage}%` }}
          />
        </div>
      </div>

      {/* Epic list */}
      <div className="space-y-2">
        {Array.from({ length: totalEpics }, (_, i) => {
          const epicNum = i + 1
          const isDone = i < completedEpics
          const isCurrent = i === completedEpics && status === 'IN_PROGRESS'

          return (
            <div key={i} className="flex items-center gap-3 text-sm">
              {isDone ? (
                <span className="text-green-600 font-bold w-5 text-center">&#10003;</span>
              ) : isCurrent ? (
                <span className="w-5 text-center">
                  <span className="inline-block w-3 h-3 border-2 border-blue-600 border-t-transparent rounded-full animate-spin" />
                </span>
              ) : (
                <span className="text-gray-300 w-5 text-center">&#9675;</span>
              )}
              <span className={
                isDone ? 'text-gray-600' :
                isCurrent ? 'text-blue-700 font-medium' :
                'text-gray-400'
              }>
                Epic {epicNum}
                {isCurrent && currentEpic && (
                  <span className="ml-1 text-blue-500">: {currentEpic}</span>
                )}
                {isCurrent && <span className="ml-2 text-xs text-blue-400">&#8592; in progress</span>}
              </span>
            </div>
          )
        })}
      </div>
    </div>
  )
}
