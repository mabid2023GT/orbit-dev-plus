import { useState, useEffect } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import Header from '../components/layout/Header'
import BacklogTree from '../components/sprint/BacklogTree'
import ReviewPanel from '../components/review/ReviewPanel'
import PhaseTracker from '../components/dashboard/PhaseTracker'
import ProjectHeader from '../components/project/ProjectHeader'
import ReadOnlyBanner from '../components/shared/ReadOnlyBanner'
import { sprintApi } from '../api/sprintApi'
import { requirementsApi } from '../api/requirementsApi'
import { projectApi } from '../api/projectApi'
import { formatHours, formatSpeedup } from '../utils/formatEstimate'
import { isPhaseCompleted } from '../utils/phaseUtils'
import type { SprintPlanResponse } from '../types/sprint'
import type { ProjectPhase } from '../types/project'

type ApiError = { response?: { data?: { error?: string; message?: string } } }

function getErrorInfo(err: unknown): { code: string | null; message: string } {
  const apiErr = err as ApiError
  return {
    code: apiErr.response?.data?.error ?? null,
    message: apiErr.response?.data?.message ?? 'An unexpected error occurred',
  }
}

export default function SprintPlannerPage() {
  const { id: projectId } = useParams<{ id: string }>()
  const navigate = useNavigate()

  const [plan, setPlan] = useState<SprintPlanResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [generating, setGenerating] = useState(false)
  const [actionLoading, setActionLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [errorCode, setErrorCode] = useState<string | null>(null)
  const [hasExistingData, setHasExistingData] = useState(false)
  const [requirementsReady, setRequirementsReady] = useState(true)
  const [projectPhase, setProjectPhase] = useState<ProjectPhase>('SPRINT_PLANNING')

  // On mount: check for existing data first (free — no Claude call)
  useEffect(() => {
    if (!projectId) return
    loadExistingPlan()
  }, [projectId])

  const loadExistingPlan = async () => {
    setLoading(true)
    setError(null)
    try {
      // Load project phase for read-only detection
      try {
        const projRes = await projectApi.get(projectId!)
        setProjectPhase(projRes.data.data.phase)
      } catch { /* ignore — default to current phase */ }

      // Check if requirements are confirmed before allowing sprint planning
      const reqRes = await requirementsApi.get(projectId!)
      const reqData = reqRes.data.data
      if (!reqData || !('requirements' in reqData) || !reqData.requirements?.length || reqData.version?.status !== 'CONFIRMED') {
        setRequirementsReady(false)
        setLoading(false)
        return
      }
      setRequirementsReady(true)

      const res = await sprintApi.get(projectId!)
      const data = res.data.data
      if (data && 'epics' in data && data.epics) {
        setPlan(data as SprintPlanResponse)
        setHasExistingData(true)
      }
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } }).response?.data?.message
      setError(msg ?? 'Failed to load existing sprint plan')
    } finally {
      setLoading(false)
    }
  }

  const generate = async () => {
    setGenerating(true)
    setError(null)
    setErrorCode(null)
    try {
      const res = await sprintApi.generate(projectId!)
      setPlan(res.data.data)
      setHasExistingData(true)
    } catch (err: unknown) {
      const info = getErrorInfo(err)
      setError(info.message)
      setErrorCode(info.code)
    } finally {
      setGenerating(false)
    }
  }

  const handleRegenerate = () => {
    if (!window.confirm('This will call Claude again and replace your current plan. Continue?')) {
      return
    }
    generate()
  }

  const handleFeedback = async (feedback: string) => {
    setActionLoading(true)
    setError(null)
    try {
      const res = await sprintApi.revise(projectId!, feedback)
      setPlan(res.data.data)
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } }).response?.data?.message
      setError(msg ?? 'Failed to revise sprint plan')
      throw err
    } finally {
      setActionLoading(false)
    }
  }

  const handleConfirm = async () => {
    setActionLoading(true)
    setError(null)
    try {
      await sprintApi.confirm(projectId!)
      navigate(`/projects/${projectId}/adr`)
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } }).response?.data?.message
      setError(msg ?? 'Failed to confirm sprint plan')
    } finally {
      setActionLoading(false)
    }
  }

  return (
    <div>
      <Header title="Phase 1: Sprint Planner" />
      <div className="p-8">
        <ProjectHeader projectId={projectId!} />
        <PhaseTracker currentPhase={projectPhase} projectId={projectId} viewingPhase="SPRINT_PLANNING" />

        {loading ? (
          <div className="text-center py-20">
            <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <p className="text-gray-500 mt-4">Loading sprint plan...</p>
          </div>
        ) : !requirementsReady ? (
          <div className="text-center py-20 bg-white rounded-xl border border-gray-200">
            <p className="text-gray-600 mb-2 font-medium">Complete requirements extraction first</p>
            <p className="text-sm text-gray-400 mb-6">
              The Sprint Planner needs confirmed requirements to generate a backlog.
            </p>
            <Link
              to={`/projects/${projectId}/requirements`}
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors inline-block"
            >
              Go to Requirements
            </Link>
          </div>
        ) : generating ? (
          <div className="text-center py-20">
            <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <p className="text-gray-500 mt-4">Generating sprint plan from Claude...</p>
            <p className="text-xs text-gray-400 mt-1">This may take a minute</p>
          </div>
        ) : plan ? (
          isPhaseCompleted(projectPhase, 'SPRINT_PLANNING') ? (
            // Read-only mode — phase is completed
            <div>
              <ReadOnlyBanner />
              <div className="mb-4 space-y-1">
                <div className="flex items-center gap-6 text-sm text-gray-600">
                  <span><strong>{plan.totalTickets}</strong> tickets</span>
                  <span><strong>{plan.totalStoryPoints}</strong> story points</span>
                  <span><strong>{plan.epics.length}</strong> epics</span>
                </div>
                {plan.totalHumanDevHours && plan.totalHumanDevHours > 0 && (
                  <div className="flex items-center gap-4 text-sm">
                    <span className="text-gray-500">
                      👤 ~<strong>{formatHours(plan.totalHumanDevHours)}</strong> dev-time (human)
                    </span>
                    {plan.totalVibeCodingHours && plan.totalVibeCodingHours > 0 && (
                      <>
                        <span className="text-green-600">
                          ⚡ ~<strong>{formatHours(plan.totalVibeCodingHours)}</strong> dev-time (vibe coding)
                        </span>
                        {formatSpeedup(plan.totalHumanDevHours, plan.totalVibeCodingHours) && (
                          <span className="text-blue-600 font-medium">
                            {formatSpeedup(plan.totalHumanDevHours, plan.totalVibeCodingHours)}
                          </span>
                        )}
                      </>
                    )}
                  </div>
                )}
              </div>

              <BacklogTree epics={plan.epics} />

              {plan.risks.length > 0 && (
                <div className="mt-6 p-4 bg-amber-50 border border-amber-200 rounded-lg">
                  <h4 className="text-sm font-semibold text-amber-800 mb-2">Risks & Unknowns</h4>
                  <ul className="list-disc list-inside space-y-1">
                    {plan.risks.map((risk, i) => (
                      <li key={i} className="text-sm text-amber-700">{risk}</li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          ) : (
            // Active mode — full review panel
            <ReviewPanel
              onFeedback={handleFeedback}
              onConfirm={handleConfirm}
              loading={actionLoading}
              error={error}
              onRetry={handleRegenerate}
            >
              <div className="mb-4 space-y-1">
                <div className="flex items-center gap-6 text-sm text-gray-600">
                  <span><strong>{plan.totalTickets}</strong> tickets</span>
                  <span><strong>{plan.totalStoryPoints}</strong> story points</span>
                  <span><strong>{plan.epics.length}</strong> epics</span>
                  {hasExistingData && (
                    <button
                      onClick={handleRegenerate}
                      className="ml-auto text-xs text-gray-400 hover:text-red-600 transition-colors"
                    >
                      Re-generate
                    </button>
                  )}
                </div>
                {plan.totalHumanDevHours && plan.totalHumanDevHours > 0 && (
                  <div className="flex items-center gap-4 text-sm">
                    <span className="text-gray-500">
                      👤 ~<strong>{formatHours(plan.totalHumanDevHours)}</strong> dev-time (human)
                    </span>
                    {plan.totalVibeCodingHours && plan.totalVibeCodingHours > 0 && (
                      <>
                        <span className="text-green-600">
                          ⚡ ~<strong>{formatHours(plan.totalVibeCodingHours)}</strong> dev-time (vibe coding)
                        </span>
                        {formatSpeedup(plan.totalHumanDevHours, plan.totalVibeCodingHours) && (
                          <span className="text-blue-600 font-medium">
                            {formatSpeedup(plan.totalHumanDevHours, plan.totalVibeCodingHours)}
                          </span>
                        )}
                      </>
                    )}
                  </div>
                )}
              </div>

              <BacklogTree epics={plan.epics} />

              {plan.risks.length > 0 && (
                <div className="mt-6 p-4 bg-amber-50 border border-amber-200 rounded-lg">
                  <h4 className="text-sm font-semibold text-amber-800 mb-2">Risks & Unknowns</h4>
                  <ul className="list-disc list-inside space-y-1">
                    {plan.risks.map((risk, i) => (
                      <li key={i} className="text-sm text-amber-700">{risk}</li>
                    ))}
                  </ul>
                </div>
              )}
            </ReviewPanel>
          )
        ) : error ? (
          <div className="text-center py-20">
            {errorCode === 'CLAUDE_DISABLED' ? (
              <>
                <p className="text-yellow-700 mb-2 font-medium">Claude API is currently turned off.</p>
                <p className="text-sm text-gray-500 mb-4">
                  To use this feature, go to{' '}
                  <Link to="/dev" className="text-blue-600 underline hover:text-blue-700">Dev Tools</Link>
                  {' '}and turn Claude on. Note: enabling Claude will use your API key and charges will apply.
                </p>
              </>
            ) : (
              <>
                <p className="text-red-600 mb-4">{error}</p>
                <button
                  onClick={generate}
                  className="px-4 py-2 bg-blue-600 text-white rounded-lg text-sm hover:bg-blue-700 transition-colors"
                >
                  Retry
                </button>
              </>
            )}
          </div>
        ) : (
          <div className="text-center py-20 bg-white rounded-xl border border-gray-200">
            <p className="text-gray-500 mb-2">No sprint plan generated yet.</p>
            <p className="text-xs text-gray-400 mb-6">This will call Claude to generate a sprint backlog from your project description and files.</p>
            <button
              onClick={generate}
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors"
            >
              Generate Sprint Plan
            </button>
          </div>
        )}
      </div>
    </div>
  )
}
