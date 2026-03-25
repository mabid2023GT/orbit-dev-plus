import { useState, useEffect } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import Header from '../components/layout/Header'
import AdrCard from '../components/adr/AdrCard'
import ReviewPanel from '../components/review/ReviewPanel'
import PhaseTracker from '../components/dashboard/PhaseTracker'
import ProjectHeader from '../components/project/ProjectHeader'
import ReadOnlyBanner from '../components/shared/ReadOnlyBanner'
import { adrApi } from '../api/adrApi'
import { projectApi } from '../api/projectApi'
import { isPhaseCompleted } from '../utils/phaseUtils'
import type { AdrResponse } from '../types/adr'
import type { ProjectPhase } from '../types/project'

type ApiError = { response?: { data?: { error?: string; message?: string } } }

function getErrorInfo(err: unknown): { code: string | null; message: string } {
  const apiErr = err as ApiError
  return {
    code: apiErr.response?.data?.error ?? null,
    message: apiErr.response?.data?.message ?? 'An unexpected error occurred',
  }
}

export default function AdrGeneratorPage() {
  const { id: projectId } = useParams<{ id: string }>()
  const navigate = useNavigate()

  const [adrs, setAdrs] = useState<AdrResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [generating, setGenerating] = useState(false)
  const [actionLoading, setActionLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [errorCode, setErrorCode] = useState<string | null>(null)
  const [hasExistingData, setHasExistingData] = useState(false)
  const [sprintConfirmed, setSprintConfirmed] = useState(true)
  const [projectPhase, setProjectPhase] = useState<ProjectPhase>('ADR_GENERATION')

  useEffect(() => {
    if (!projectId) return
    loadExistingAdrs()
  }, [projectId])

  const loadExistingAdrs = async () => {
    setLoading(true)
    setError(null)
    try {
      // Load project phase for read-only detection
      try {
        const projRes = await projectApi.get(projectId!)
        setProjectPhase(projRes.data.data.phase)
      } catch { /* ignore */ }

      const res = await adrApi.get(projectId!)
      const data = res.data.data
      if (data && 'adrs' in data && data.adrs?.length) {
        setAdrs(data as AdrResponse)
        setHasExistingData(true)
      }
    } catch (err: unknown) {
      const info = getErrorInfo(err)
      // If phase not ready, sprint plan isn't confirmed yet
      if (info.code === 'PHASE_NOT_READY') {
        setSprintConfirmed(false)
      } else {
        setError(info.message)
      }
    } finally {
      setLoading(false)
    }
  }

  const generate = async () => {
    setGenerating(true)
    setError(null)
    setErrorCode(null)
    try {
      const res = await adrApi.generate(projectId!)
      setAdrs(res.data.data)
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
    if (!window.confirm('This will call Claude again and replace the current ADRs. Continue?')) {
      return
    }
    generate()
  }

  const handleFeedback = async (feedback: string) => {
    setActionLoading(true)
    setError(null)
    try {
      const res = await adrApi.revise(projectId!, feedback)
      setAdrs(res.data.data)
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } }).response?.data?.message
      setError(msg ?? 'Failed to revise ADRs')
      throw err
    } finally {
      setActionLoading(false)
    }
  }

  const handleConfirm = async () => {
    setActionLoading(true)
    setError(null)
    try {
      await adrApi.confirm(projectId!)
      navigate(`/projects/${projectId}/planner`)
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } }).response?.data?.message
      setError(msg ?? 'Failed to confirm ADRs')
    } finally {
      setActionLoading(false)
    }
  }

  const renderAdrList = () => (
    <div className="space-y-4">
      {adrs!.adrs.map((adr, i) => (
        <AdrCard key={i} adr={adr} index={i} />
      ))}

      {adrs!.ticketUpdates.length > 0 && (
        <div className="p-4 bg-gray-50 border border-gray-200 rounded-lg">
          <h4 className="text-sm font-semibold text-gray-700 mb-2">
            Ticket Updates ({adrs!.ticketUpdates.length})
          </h4>
          <ul className="space-y-1">
            {adrs!.ticketUpdates.map((update, i) => (
              <li key={i} className="text-sm text-gray-600">
                <span className="font-mono text-blue-600">{update.ticketDisplayId}</span>
                {' — '}
                {update.addToDescription.length > 120
                  ? update.addToDescription.substring(0, 120) + '...'
                  : update.addToDescription}
              </li>
            ))}
          </ul>
        </div>
      )}

      {adrs!.newTickets.length > 0 && (
        <div className="p-4 bg-green-50 border border-green-200 rounded-lg">
          <h4 className="text-sm font-semibold text-green-800 mb-2">
            New Tickets to Create ({adrs!.newTickets.length})
          </h4>
          <ul className="space-y-1">
            {adrs!.newTickets.map((ticket, i) => (
              <li key={i} className="text-sm text-green-700">
                <span className="font-medium">{ticket.title}</span>
                {ticket.parentDisplayId && (
                  <span className="text-green-500 ml-1">(under {ticket.parentDisplayId})</span>
                )}
                {ticket.storyPoints > 0 && (
                  <span className="ml-2 text-xs text-green-600">{ticket.storyPoints} pts</span>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )

  return (
    <div>
      <Header title="Phase 2: ADR Generator" />
      <div className="p-8">
        <ProjectHeader projectId={projectId!} />
        <PhaseTracker currentPhase={projectPhase} projectId={projectId} viewingPhase="ADR_GENERATION" />

        {loading ? (
          <div className="text-center py-20">
            <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <p className="text-gray-500 mt-4">Loading ADRs...</p>
          </div>
        ) : !sprintConfirmed ? (
          <div className="text-center py-20 bg-white rounded-xl border border-gray-200">
            <p className="text-gray-600 mb-2 font-medium">Complete sprint planning first</p>
            <p className="text-sm text-gray-400 mb-6">
              The ADR Generator needs a confirmed sprint plan to analyze architecture decisions.
            </p>
            <Link
              to={`/projects/${projectId}/sprint`}
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors inline-block"
            >
              Go to Sprint Planner
            </Link>
          </div>
        ) : generating ? (
          <div className="text-center py-20">
            <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <p className="text-gray-500 mt-4">Generating architecture decisions from Claude...</p>
            <p className="text-xs text-gray-400 mt-1">This may take a minute</p>
          </div>
        ) : adrs ? (
          isPhaseCompleted(projectPhase, 'ADR_GENERATION') ? (
            <div>
              <ReadOnlyBanner />
              <div className="mb-4 text-sm text-gray-600">
                <strong>{adrs.adrs.length}</strong> architecture decisions
              </div>
              {renderAdrList()}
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
                <span><strong>{adrs.adrs.length}</strong> architecture decisions</span>
                {hasExistingData && (
                  <button
                    onClick={handleRegenerate}
                    className="ml-auto text-xs text-gray-400 hover:text-red-600 transition-colors"
                  >
                    Re-generate
                  </button>
                )}
              </div>
              {renderAdrList()}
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
            <p className="text-gray-500 mb-2">No architecture decisions generated yet.</p>
            <p className="text-xs text-gray-400 mb-6">
              This will call Claude to analyze your confirmed backlog and generate Architecture Decision Records.
            </p>
            <button
              onClick={generate}
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors"
            >
              Generate ADRs
            </button>
          </div>
        )}
      </div>
    </div>
  )
}
