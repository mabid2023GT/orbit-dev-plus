import { useState } from 'react'
import type { CoverageReport as CoverageReportType } from '../../types/requirement'

interface CoverageReportProps {
  report: CoverageReportType
}

export default function CoverageReport({ report }: CoverageReportProps) {
  const [showGaps, setShowGaps] = useState(false)

  const barColor =
    report.coveragePercentage >= 90 ? 'bg-green-500'
    : report.coveragePercentage >= 70 ? 'bg-yellow-500'
    : 'bg-red-500'

  const textColor =
    report.coveragePercentage >= 90 ? 'text-green-700'
    : report.coveragePercentage >= 70 ? 'text-yellow-700'
    : 'text-red-700'

  return (
    <div className="p-4 rounded-lg border border-gray-200 bg-white mb-6">
      <div className="flex items-center justify-between mb-2">
        <h4 className="text-sm font-semibold text-gray-800">Requirements Coverage</h4>
        <span className={`text-sm font-bold ${textColor}`}>
          {report.coveragePercentage}%
        </span>
      </div>

      <div className="w-full h-2 bg-gray-200 rounded-full overflow-hidden mb-2">
        <div
          className={`h-full ${barColor} rounded-full transition-all`}
          style={{ width: `${Math.min(report.coveragePercentage, 100)}%` }}
        />
      </div>

      <p className="text-xs text-gray-500">
        {report.coveredTopics} of {report.totalTopics} topics covered
      </p>

      {report.coveragePercentage >= 100 && (
        <p className="text-sm text-green-600 mt-2 font-medium">
          ✓ All topics covered
        </p>
      )}

      {report.gaps.length > 0 && (
        <div className="mt-3">
          <button
            onClick={() => setShowGaps(!showGaps)}
            className="text-xs text-yellow-700 hover:text-yellow-800 font-medium"
          >
            {showGaps ? '▼ Hide gaps' : '▶ Show gaps'} ({report.gaps.length} potential gaps)
          </button>

          {showGaps && (
            <ul className="mt-2 space-y-1">
              {report.gaps.map((gap, i) => (
                <li key={i} className="text-xs text-yellow-700 bg-yellow-50 px-3 py-1.5 rounded border border-yellow-200">
                  ⚠ {gap}
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  )
}
