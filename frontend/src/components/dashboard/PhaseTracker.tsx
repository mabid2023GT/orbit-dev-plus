import { Link } from 'react-router-dom'
import type { ProjectPhase } from '../../types/project'
import { getPhaseRoute } from '../../utils/phaseUtils'

interface PhaseStep {
  key: ProjectPhase | string
  label: string
  soon?: boolean
}

const phases: PhaseStep[] = [
  { key: 'REQUIREMENTS_EXTRACTION', label: 'Requirements' },
  { key: 'SPRINT_PLANNING', label: 'Sprint Plan' },
  { key: 'ADR_GENERATION', label: 'Architecture Decisions' },
  { key: 'DEV_PLANNING', label: 'Dev Plan' },
  { key: 'EXPORT_INTEGRATE', label: 'Export & Integrate', soon: true },
  { key: 'DEVELOPMENT', label: 'Development', soon: true },
  { key: 'DEPLOYMENT', label: 'Deployment', soon: true },
  { key: 'MONITORING', label: 'Monitoring', soon: true },
]

const activePhases = phases.filter((p) => !p.soon)

interface PhaseTrackerProps {
  currentPhase: ProjectPhase
  projectId?: string
  viewingPhase?: ProjectPhase | string
}

export default function PhaseTracker({ currentPhase, projectId, viewingPhase }: PhaseTrackerProps) {
  const currentActiveIndex = activePhases.findIndex((p) => p.key === currentPhase)
  const isComplete = currentPhase === 'COMPLETED'

  // Build flat list of nodes and connectors as siblings
  const items: React.ReactNode[] = []

  phases.forEach((phase, i) => {
    const isSoon = !!phase.soon
    const isViewing = viewingPhase === phase.key

    let done = false
    let active = false
    let clickable = false

    if (!isSoon) {
      const activeIdx = activePhases.findIndex((p) => p.key === phase.key)
      done = isComplete || activeIdx < currentActiveIndex
      active = !isComplete && activeIdx === currentActiveIndex
      clickable = (done || active) && !!projectId
    }

    const circleContent = isSoon ? (
      <span className="text-violet-400">{i + 1}</span>
    ) : done ? (
      <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={3}>
        <path strokeLinecap="round" strokeLinejoin="round" d="M5 13l4 4L19 7" />
      </svg>
    ) : (
      i + 1
    )

    const circleClass = isSoon
      ? 'w-10 h-10 rounded-full flex items-center justify-center text-sm font-bold border-2 border-dashed border-violet-300 bg-violet-50 text-violet-400'
      : `w-10 h-10 rounded-full flex items-center justify-center text-sm font-bold transition-all duration-300 ${
          isViewing
            ? 'bg-blue-600 text-white shadow-lg ring-4 ring-blue-200 ring-offset-2'
            : done
              ? 'bg-emerald-500 text-white shadow-md'
              : active
                ? 'bg-white text-emerald-700 ring-4 ring-emerald-200 shadow-sm font-bold'
                : 'bg-gray-100 text-gray-400'
        } ${clickable ? 'hover:scale-110 hover:shadow-lg cursor-pointer' : ''}`

    const labelClass = isSoon
      ? 'text-[10px] mt-1.5 text-center text-violet-400'
      : `text-[10px] mt-1.5 text-center transition-colors duration-300 ${
          isViewing
            ? 'text-blue-700 font-bold'
            : done
              ? 'text-emerald-600 font-medium'
              : active
                ? 'text-emerald-700 font-bold'
                : 'text-gray-400'
        }`

    // Node (fixed width so connectors get equal space)
    items.push(
      <div key={phase.key} className="w-20 shrink-0 flex flex-col items-center">
        {clickable && !isSoon ? (
          <Link to={getPhaseRoute(projectId!, phase.key as ProjectPhase)} className="flex flex-col items-center group">
            <div className={circleClass}>{circleContent}</div>
            <span className={`${labelClass} ${isViewing ? 'group-hover:text-blue-700' : 'group-hover:text-emerald-700'}`}>{phase.label}</span>
          </Link>
        ) : (
          <>
            <div className={circleClass}>{circleContent}</div>
            <span className={labelClass}>{phase.label}</span>
            {isSoon && (
              <span className="mt-1 px-1.5 py-0.5 text-[9px] font-semibold rounded-full bg-violet-100 text-violet-600">
                SOON
              </span>
            )}
          </>
        )}
        {isViewing && !isSoon && (
          <div className="w-6 h-1 rounded-full bg-blue-500 mt-1.5 transition-all duration-300" />
        )}
      </div>
    )

    // Connector line between nodes
    if (i < phases.length - 1) {
      const nextPhase = phases[i + 1]
      const touchesSoon = isSoon || !!nextPhase.soon
      const lineColor = done && !isSoon && !nextPhase.soon
        ? 'bg-emerald-500'
        : touchesSoon
          ? 'bg-violet-200'
          : 'bg-gray-200'

      items.push(
        <div key={`conn-${i}`} className="flex-1 flex items-center" style={{ marginTop: '18px' }}>
          <div className={`h-1 w-full rounded-full ${lineColor}`} />
        </div>
      )
    }
  })

  return (
    <div className="flex justify-center mb-6 w-full">
      <div className="flex items-start w-full max-w-4xl">
        {items}
      </div>
    </div>
  )
}
