import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { projectApi } from '../api/projectApi'
import type { ProjectListItem, ProjectPhase } from '../types/project'
import Header from '../components/layout/Header'

const PHASE_LABELS: Record<ProjectPhase, string> = {
  REQUIREMENTS_EXTRACTION: 'Requirements',
  SPRINT_PLANNING: 'Sprint Planning',
  ADR_GENERATION: 'ADR Generation',
  DEV_PLANNING: 'Dev Planning',
  DEVELOPMENT: 'Development',
  COMPLETED: 'Completed',
}

interface PhaseRow {
  key: ProjectPhase | string
  label: string
  soon?: boolean
}

const ALL_PHASES: PhaseRow[] = [
  { key: 'REQUIREMENTS_EXTRACTION', label: 'Requirements' },
  { key: 'SPRINT_PLANNING', label: 'Sprint Planning' },
  { key: 'ADR_GENERATION', label: 'Architecture Decisions' },
  { key: 'DEV_PLANNING', label: 'Dev Planning' },
  { key: 'EXPORT_INTEGRATE', label: 'Export & Integrate', soon: true },
  { key: 'DEVELOPMENT', label: 'Development', soon: true },
  { key: 'DEPLOYMENT', label: 'Deployment', soon: true },
  { key: 'MONITORING', label: 'Monitoring', soon: true },
  { key: 'COMPLETED', label: 'Completed' },
]

export default function DashboardPage() {
  const [projects, setProjects] = useState<ProjectListItem[]>([])
  const [deletedCount, setDeletedCount] = useState(0)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)

  useEffect(() => {
    Promise.all([
      projectApi.list(),
      projectApi.stats(),
    ])
      .then(([listRes, statsRes]) => {
        setProjects(listRes.data.data)
        setDeletedCount(statsRes.data.data.deletedProjects)
      })
      .catch(() => setLoadError('Failed to load dashboard data.'))
      .finally(() => setLoading(false))
  }, [])

  const totalProjects = projects.length
  const totalTickets = projects.reduce((sum, p) => sum + p.ticketCount, 0)

  const phaseCounts = projects.reduce<Record<string, number>>((acc, p) => {
    acc[p.phase] = (acc[p.phase] || 0) + 1
    return acc
  }, {})

  return (
    <div>
      <Header title="Dashboard" />
      <div className="p-8">
        {loading ? (
          <p className="text-gray-500">Loading dashboard...</p>
        ) : loadError ? (
          <div className="text-center py-20 bg-white rounded-xl border border-gray-200">
            <p className="text-red-600 mb-4">{loadError}</p>
            <button
              onClick={() => window.location.reload()}
              className="px-4 py-2 bg-blue-600 text-white rounded-lg text-sm hover:bg-blue-700 transition-colors"
            >
              Retry
            </button>
          </div>
        ) : totalProjects === 0 ? (
          <div className="text-center py-20 bg-white rounded-xl border border-gray-200">
            <p className="text-gray-500 mb-4">No projects yet. Create one to get started.</p>
            <Link
              to="/projects/new"
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors"
            >
              Create Your First Project
            </Link>
          </div>
        ) : (
          <>
            {/* Summary Cards */}
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 mb-8">
              <div className="bg-white rounded-xl border border-gray-200 p-6">
                <p className="text-sm text-gray-500 mb-1">Active Projects</p>
                <p className="text-3xl font-bold text-gray-900">{totalProjects}</p>
              </div>
              <div className="bg-white rounded-xl border border-gray-200 p-6">
                <p className="text-sm text-gray-500 mb-1">Total Tickets</p>
                <p className="text-3xl font-bold text-gray-900">{totalTickets}</p>
              </div>
              <div className="bg-white rounded-xl border border-gray-200 p-6">
                <p className="text-sm text-gray-500 mb-1">Completed</p>
                <p className="text-3xl font-bold text-gray-900">{phaseCounts['COMPLETED'] || 0}</p>
              </div>
              <div className="bg-white rounded-xl border border-gray-200 p-6">
                <p className="text-sm text-gray-500 mb-1">Deleted</p>
                <p className="text-3xl font-bold text-gray-400">{deletedCount}</p>
              </div>
            </div>

            {/* Projects by Phase */}
            <div className="bg-white rounded-xl border border-gray-200 p-6">
              <h3 className="text-lg font-semibold text-gray-900 mb-4">Projects by Phase</h3>
              <div className="space-y-3">
                {ALL_PHASES.map((phase) => {
                  const count = phaseCounts[phase.key] || 0
                  const pct = totalProjects > 0 ? Math.round((count / totalProjects) * 100) : 0
                  return (
                    <div key={phase.key}>
                      <div className="flex items-center justify-between mb-1">
                        <span className={`text-sm ${phase.soon ? 'text-violet-400' : 'text-gray-700'}`}>
                          {phase.label}
                          {phase.soon && (
                            <span className="ml-2 px-1.5 py-0.5 text-[9px] font-semibold rounded-full bg-violet-100 text-violet-600">
                              SOON
                            </span>
                          )}
                        </span>
                        <span className={`text-sm font-medium ${phase.soon ? 'text-violet-300' : 'text-gray-900'}`}>{count}</span>
                      </div>
                      <div className="w-full bg-gray-100 rounded-full h-2">
                        <div
                          className={`h-2 rounded-full transition-all ${phase.soon ? 'bg-violet-300' : 'bg-blue-600'}`}
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    </div>
                  )
                })}
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  )
}
