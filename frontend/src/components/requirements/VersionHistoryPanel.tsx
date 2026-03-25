import type { RequirementVersion } from '../../types/requirement'

const statusColors: Record<string, string> = {
  DRAFT: 'bg-yellow-100 text-yellow-700',
  CONFIRMED: 'bg-green-100 text-green-700',
  SUPERSEDED: 'bg-gray-100 text-gray-500',
}

interface VersionHistoryPanelProps {
  versions: RequirementVersion[]
  onSelectVersion: (versionNumber: number) => void
}

export default function VersionHistoryPanel({ versions, onSelectVersion }: VersionHistoryPanelProps) {
  if (versions.length === 0) {
    return <p className="text-sm text-gray-400">No versions yet.</p>
  }

  return (
    <div className="space-y-2">
      <h4 className="text-sm font-semibold text-gray-700 mb-3">Version History</h4>
      {versions.map((v) => (
        <button
          key={v.version}
          onClick={() => onSelectVersion(v.version)}
          className="w-full text-left p-3 rounded-lg border border-gray-200 hover:bg-gray-50 transition-colors"
        >
          <div className="flex items-center justify-between">
            <span className="text-sm font-medium text-gray-800">Version {v.version}</span>
            <span className={`px-2 py-0.5 text-xs font-medium rounded-full ${statusColors[v.status] || 'bg-gray-100'}`}>
              {v.status}
            </span>
          </div>
          <div className="flex items-center gap-3 mt-1">
            <span className="text-xs text-gray-500">{v.totalRequirements} requirements</span>
            {v.confirmedAt && (
              <span className="text-xs text-gray-400">
                Confirmed: {new Date(v.confirmedAt).toLocaleDateString()}
              </span>
            )}
          </div>
          {v.changeSummary && (
            <p className="text-xs text-gray-400 mt-1 truncate">{v.changeSummary}</p>
          )}
        </button>
      ))}
    </div>
  )
}
