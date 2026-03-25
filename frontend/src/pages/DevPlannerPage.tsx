import { useState, useEffect, useRef } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import Header from '../components/layout/Header'
import ReviewPanel from '../components/review/ReviewPanel'
import PhaseTracker from '../components/dashboard/PhaseTracker'
import ProjectHeader from '../components/project/ProjectHeader'
import ReadOnlyBanner from '../components/shared/ReadOnlyBanner'
import QueueList from '../components/planner/QueueList'
import DependencyGraph from '../components/planner/DependencyGraph'
import EnrichmentProgress from '../components/planner/EnrichmentProgress'
import { plannerApi } from '../api/plannerApi'
import { projectApi } from '../api/projectApi'
import { isPhaseCompleted } from '../utils/phaseUtils'
import type { DevPlanResponse, EnrichmentProgress as EnrichmentProgressType } from '../types/planner'
import type { ProjectPhase } from '../types/project'

type ApiError = { response?: { data?: { error?: string; message?: string } } }

function getErrorInfo(err: unknown): { code: string | null; message: string } {
  const apiErr = err as ApiError
  return {
    code: apiErr.response?.data?.error ?? null,
    message: apiErr.response?.data?.message ?? 'An unexpected error occurred',
  }
}

export default function DevPlannerPage() {
  const { id: projectId } = useParams<{ id: string }>()
  const navigate = useNavigate()

  const [plan, setPlan] = useState<DevPlanResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [generating, setGenerating] = useState(false)
  const [actionLoading, setActionLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [errorCode, setErrorCode] = useState<string | null>(null)
  const [hasExistingData, setHasExistingData] = useState(false)
  const [adrConfirmed, setAdrConfirmed] = useState(true)
  const [projectPhase, setProjectPhase] = useState<ProjectPhase>('DEV_PLANNING')
  const [enrichmentProgress, setEnrichmentProgress] = useState<EnrichmentProgressType | null>(null)

  const pollRef = useRef<ReturnType<typeof setInterval> | null>(null)

  useEffect(() => {
    if (!projectId) return
    loadExistingPlan()
    return () => { if (pollRef.current) clearInterval(pollRef.current) }
  }, [projectId])

  const loadExistingPlan = async () => {
    setLoading(true)
    setError(null)
    try {
      try {
        const projRes = await projectApi.get(projectId!)
        setProjectPhase(projRes.data.data.phase)
      } catch { /* ignore */ }

      const res = await plannerApi.get(projectId!)
      const data = res.data.data
      if (data && 'queue' in data && Array.isArray(data.queue) && data.queue.length > 0) {
        setPlan(data as DevPlanResponse)
        setHasExistingData(true)
      }
    } catch (err: unknown) {
      const info = getErrorInfo(err)
      if (info.code === 'PHASE_NOT_READY') {
        setAdrConfirmed(false)
      } else {
        setError(info.message)
      }
    } finally {
      setLoading(false)
    }
  }

  const startProgressPolling = () => {
    pollRef.current = setInterval(async () => {
      try {
        const res = await plannerApi.getProgress(projectId!)
        setEnrichmentProgress(res.data.data)
        if (res.data.data.status === 'COMPLETED' || res.data.data.status === 'FAILED') {
          if (pollRef.current) clearInterval(pollRef.current)
        }
      } catch { /* ignore polling errors */ }
    }, 3000)
  }

  const generate = async () => {
    setGenerating(true)
    setPlan(null)
    setError(null)
    setErrorCode(null)
    setEnrichmentProgress({ completedEpics: 0, totalEpics: 0, currentEpic: null, status: 'IN_PROGRESS', errorMessage: null })
    startProgressPolling()

    try {
      const res = await plannerApi.generate(projectId!)
      setPlan(res.data.data)
      setHasExistingData(true)
    } catch (err: unknown) {
      const info = getErrorInfo(err)
      setError(info.message)
      setErrorCode(info.code)
    } finally {
      setGenerating(false)
      setEnrichmentProgress(null)
      if (pollRef.current) clearInterval(pollRef.current)
    }
  }

  const handleRegenerate = () => {
    if (!window.confirm('This will call Claude again and replace the current plan. Continue?')) return
    generate()
  }

  const handleFeedback = async (feedback: string) => {
    setGenerating(true)
    setPlan(null)
    setActionLoading(true)
    setError(null)
    setEnrichmentProgress({ completedEpics: 0, totalEpics: 0, currentEpic: null, status: 'IN_PROGRESS', errorMessage: null })
    startProgressPolling()

    try {
      const res = await plannerApi.revise(projectId!, feedback)
      setPlan(res.data.data)
      setHasExistingData(true)
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } }).response?.data?.message
      setError(msg ?? 'Failed to revise plan')
    } finally {
      setGenerating(false)
      setActionLoading(false)
      setEnrichmentProgress(null)
      if (pollRef.current) clearInterval(pollRef.current)
    }
  }

  const handleConfirm = async () => {
    setActionLoading(true)
    setError(null)
    try {
      await plannerApi.confirm(projectId!)
      navigate(`/projects/${projectId}/github`)
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } }).response?.data?.message
      setError(msg ?? 'Failed to confirm plan')
    } finally {
      setActionLoading(false)
    }
  }

  const renderPlan = () => (
    <div className="space-y-6">
      <QueueList queue={plan!.queue} criticalPath={plan!.criticalPath} ticketDetails={plan!.ticketDetails ?? {}} />
      <DependencyGraph edges={plan!.dependencyGraph} criticalPath={plan!.criticalPath} ticketDetails={plan!.ticketDetails ?? {}} queue={plan!.queue} />
    </div>
  )

  return (
    <div>
      <Header title="Phase 3: Pre-Dev Planner" />
      <div className="p-8">
        <ProjectHeader projectId={projectId!} />
        <PhaseTracker currentPhase={projectPhase} projectId={projectId} viewingPhase="DEV_PLANNING" />

        {loading ? (
          <div className="text-center py-20">
            <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <p className="text-gray-500 mt-4">Loading development plan...</p>
          </div>
        ) : !adrConfirmed ? (
          <div className="text-center py-20 bg-white rounded-xl border border-gray-200">
            <p className="text-gray-600 mb-2 font-medium">Complete ADR generation first</p>
            <p className="text-sm text-gray-400 mb-6">
              The Pre-Dev Planner needs confirmed architecture decisions to enrich tickets and build the execution queue.
            </p>
            <Link
              to={`/projects/${projectId}/adr`}
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors inline-block"
            >
              Go to ADR Generator
            </Link>
          </div>
        ) : generating ? (
          <div className="py-8">
            {enrichmentProgress ? (
              <EnrichmentProgress progress={enrichmentProgress} />
            ) : (
              <div className="text-center py-20">
                <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
                <p className="text-gray-500 mt-4">Starting enrichment pipeline...</p>
              </div>
            )}
          </div>
        ) : plan ? (
          isPhaseCompleted(projectPhase, 'DEV_PLANNING') ? (
            <div>
              <ReadOnlyBanner />
              <div className="mb-4 text-sm text-gray-600">
                <strong>{plan.queue.length}</strong> tasks in execution queue
                {plan.criticalPath.length > 0 && (
                  <span className="ml-3">&#8226; Critical path: {plan.criticalPath.length} tasks</span>
                )}
              </div>
              {renderPlan()}
            </div>
          ) : (
            <ReviewPanel
              onFeedback={handleFeedback}
              onConfirm={handleConfirm}
              loading={actionLoading}
              error={error}
              onRetry={handleRegenerate}
            >
              <div className="mb-4 flex items-center gap-4 text-sm text-gray-600">
                <span><strong>{plan.queue.length}</strong> tasks in execution queue</span>
                {plan.criticalPath.length > 0 && (
                  <span>&#8226; Critical path: {plan.criticalPath.length} tasks</span>
                )}
                {hasExistingData && (
                  <button
                    onClick={handleRegenerate}
                    className="ml-auto text-xs text-gray-400 hover:text-red-600 transition-colors"
                  >
                    Re-generate
                  </button>
                )}
              </div>
              {renderPlan()}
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
                  {' '}and turn Claude on.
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
            <p className="text-gray-500 mb-2">No development plan generated yet.</p>
            <p className="text-xs text-gray-400 mb-6">
              This will enrich your tickets with architecture context from ADRs, resolve dependencies, and generate a strictly sequential execution queue.
            </p>
            <button
              onClick={generate}
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors"
            >
              Generate Dev Plan
            </button>
          </div>
        )}
      </div>
    </div>
  )
}
