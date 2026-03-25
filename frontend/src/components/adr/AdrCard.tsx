import { useState } from 'react'
import type { AdrDto } from '../../types/adr'
import AdrOptionTable from './AdrOptionTable'

interface AdrCardProps {
  adr: AdrDto
  index: number
}

export default function AdrCard({ adr, index }: AdrCardProps) {
  const [expanded, setExpanded] = useState(true)

  return (
    <div className="bg-white border border-gray-200 rounded-xl overflow-hidden">
      <button
        onClick={() => setExpanded(!expanded)}
        className="w-full flex items-center justify-between p-5 hover:bg-gray-50 transition-colors text-left"
      >
        <div className="flex items-center gap-3">
          <span className="text-xs font-mono text-gray-400">ADR-{String(index + 1).padStart(3, '0')}</span>
          <h3 className="text-base font-semibold text-gray-900">{adr.title}</h3>
        </div>
        <svg
          className={`w-5 h-5 text-gray-400 transition-transform ${expanded ? 'rotate-180' : ''}`}
          fill="none" viewBox="0 0 24 24" stroke="currentColor"
        >
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M19 9l-7 7-7-7" />
        </svg>
      </button>

      {expanded && (
        <div className="px-5 pb-5 space-y-4">
          <div>
            <h4 className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-1">Context</h4>
            <p className="text-sm text-gray-700 leading-relaxed">{adr.context}</p>
          </div>

          <div>
            <h4 className="text-xs font-semibold text-gray-500 uppercase tracking-wide mb-2">Options</h4>
            <AdrOptionTable options={adr.options} />
          </div>

          <div className="bg-blue-50 border border-blue-100 rounded-lg p-4">
            <h4 className="text-xs font-semibold text-blue-800 uppercase tracking-wide mb-1">
              Recommendation: {adr.recommendation}
            </h4>
            <p className="text-sm text-blue-700 leading-relaxed">{adr.reasoning}</p>
          </div>
        </div>
      )}
    </div>
  )
}
