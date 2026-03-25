import { useState, useEffect } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import Header from '../components/layout/Header'
import PhaseTracker from '../components/dashboard/PhaseTracker'
import ProjectHeader from '../components/project/ProjectHeader'
import ReadOnlyBanner from '../components/shared/ReadOnlyBanner'
import ReviewPanel from '../components/review/ReviewPanel'
import RequirementCategoryGroup from '../components/requirements/RequirementCategoryGroup'
import CoverageReport from '../components/requirements/CoverageReport'
import VersionHistoryPanel from '../components/requirements/VersionHistoryPanel'
import { requirementsApi } from '../api/requirementsApi'
import { projectApi } from '../api/projectApi'
import { isPhaseCompleted } from '../utils/phaseUtils'
import type { RequirementsResponse, RequirementVersion, RequirementCategory } from '../types/requirement'
import type { ProjectPhase } from '../types/project'

type ApiError = { response?: { data?: { error?: string; message?: string } } }

function getErrorInfo(err: unknown): { code: string | null; message: string } {
  const apiErr = err as ApiError
  return {
    code: apiErr.response?.data?.error ?? null,
    message: apiErr.response?.data?.message ?? 'An unexpected error occurred',
  }
}

const categoryOrder: RequirementCategory[] = [
  'FUNCTIONAL', 'NON_FUNCTIONAL', 'TECHNICAL_CONSTRAINT',
  'INTEGRATION', 'BUSINESS_RULE', 'USER_EXPERIENCE',
]

export default function RequirementsPage() {
  const { id: projectId } = useParams<{ id: string }>()
  const navigate = useNavigate()

  const [data, setData] = useState<RequirementsResponse | null>(null)
  const [versions, setVersions] = useState<RequirementVersion[]>([])
  const [loading, setLoading] = useState(true)
  const [extracting, setExtracting] = useState(false)
  const [actionLoading, setActionLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [errorCode, setErrorCode] = useState<string | null>(null)
  const [showVersions, setShowVersions] = useState(false)
  const [projectPhase, setProjectPhase] = useState<ProjectPhase>('REQUIREMENTS_EXTRACTION')

  useEffect(() => {
    if (!projectId) return
    loadExisting()
  }, [projectId])

  const loadExisting = async () => {
    setLoading(true)
    setError(null)
    try {
      // Load project phase for read-only detection
      try {
        const projRes = await projectApi.get(projectId!)
        setProjectPhase(projRes.data.data.phase)
      } catch { /* ignore — default to current phase */ }

      const res = await requirementsApi.get(projectId!)
      const d = res.data.data
      if (d && 'requirements' in d && d.requirements && d.requirements.length > 0) {
        setData(d as RequirementsResponse)
      }
      // Also load version history
      try {
        const vRes = await requirementsApi.listVersions(projectId!)
        setVersions(vRes.data.data || [])
      } catch { /* ignore version list errors */ }
    } catch (err: unknown) {
      const msg = (err as ApiError).response?.data?.message
      setError(msg ?? 'Failed to load requirements')
    } finally {
      setLoading(false)
    }
  }

  const extract = async () => {
    setExtracting(true)
    setError(null)
    setErrorCode(null)
    try {
      const res = await requirementsApi.extract(projectId!)
      setData(res.data.data)
    } catch (err: unknown) {
      const info = getErrorInfo(err)
      setError(info.message)
      setErrorCode(info.code)
    } finally {
      setExtracting(false)
    }
  }

  const handleReextract = () => {
    if (!window.confirm('This will call Claude again and replace your current requirements. Continue?')) return
    extract()
  }

  const handleFeedback = async (feedback: string) => {
    setActionLoading(true)
    setError(null)
    try {
      const res = await requirementsApi.revise(projectId!, feedback)
      setData(res.data.data)
    } catch (err: unknown) {
      const msg = (err as ApiError).response?.data?.message
      setError(msg ?? 'Failed to revise requirements')
      throw err
    } finally {
      setActionLoading(false)
    }
  }

  const handleConfirm = async () => {
    setActionLoading(true)
    setError(null)
    try {
      await requirementsApi.confirm(projectId!)
      navigate(`/projects/${projectId}/sprint`)
    } catch (err: unknown) {
      const msg = (err as ApiError).response?.data?.message
      setError(msg ?? 'Failed to confirm requirements')
    } finally {
      setActionLoading(false)
    }
  }

  const handleSelectVersion = async (versionNumber: number) => {
    try {
      const res = await requirementsApi.getVersion(projectId!, versionNumber)
      setData(res.data.data)
      setShowVersions(false)
    } catch { /* ignore */ }
  }

  const isConfirmed = data?.version?.status === 'CONFIRMED'
  const readOnly = isPhaseCompleted(projectPhase, 'REQUIREMENTS_EXTRACTION')

  // Group requirements by category
  const groupedRequirements = data?.requirements
    ? categoryOrder
        .map((cat) => ({
          category: cat,
          requirements: data.requirements.filter((r) => r.category === cat),
        }))
        .filter((g) => g.requirements.length > 0)
    : []

  return (
    <div>
      <Header title="Requirements Extraction" />
      <div className="p-8">
        <ProjectHeader projectId={projectId!} />
        <PhaseTracker currentPhase={projectPhase} projectId={projectId} viewingPhase="REQUIREMENTS_EXTRACTION" />
        {data && versions.length > 0 && (
          <div className="flex justify-end mb-4">
            <button
              onClick={() => setShowVersions(!showVersions)}
              className="text-xs text-gray-500 hover:text-blue-600 transition-colors"
            >
              {showVersions ? 'Hide' : 'Show'} version history ({versions.length})
            </button>
          </div>
        )}

        {showVersions && (
          <div className="mb-6 p-4 bg-gray-50 rounded-lg border border-gray-200">
            <VersionHistoryPanel versions={versions} onSelectVersion={handleSelectVersion} />
          </div>
        )}

        {loading ? (
          <div className="text-center py-20">
            <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <p className="text-gray-500 mt-4">Loading requirements...</p>
          </div>
        ) : extracting ? (
          <div className="text-center py-20">
            <div className="inline-block w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <p className="text-gray-500 mt-4">Processing your files...</p>
            <p className="text-xs text-gray-400 mt-1">This may take a moment for large documents.</p>
          </div>
        ) : data && data.requirements.length > 0 ? (
          <>
            {data.coverageReport && <CoverageReport report={data.coverageReport} />}

            {isConfirmed || readOnly ? (
              // Confirmed / read-only view
              <div>
                {readOnly && <ReadOnlyBanner />}
                <div className="flex items-center justify-between mb-4">
                  <div className="flex items-center gap-3">
                    <span className="px-2 py-1 text-xs font-medium rounded-full bg-green-100 text-green-700">
                      CONFIRMED
                    </span>
                    <span className="text-sm text-gray-500">
                      Version {data.version?.version} — {data.requirements.length} requirements
                    </span>
                  </div>
                  {!readOnly && (
                    <button
                      onClick={handleReextract}
                      className="text-xs text-gray-400 hover:text-blue-600 transition-colors"
                    >
                      Revise Requirements
                    </button>
                  )}
                </div>

                {groupedRequirements.map((g) => (
                  <RequirementCategoryGroup key={g.category} category={g.category} requirements={g.requirements} />
                ))}
              </div>
            ) : (
              // Draft — review panel with feedback
              <ReviewPanel
                onFeedback={handleFeedback}
                onConfirm={handleConfirm}
                loading={actionLoading}
                error={error}
                onRetry={handleReextract}
              >
                <div className="mb-4 flex items-center gap-4 text-sm text-gray-600">
                  <span className="px-2 py-1 text-xs font-medium rounded-full bg-yellow-100 text-yellow-700">DRAFT</span>
                  <span><strong>{data.requirements.length}</strong> requirements extracted</span>
                  {data.version && <span>Version {data.version.version}</span>}
                  <button
                    onClick={handleReextract}
                    className="ml-auto text-xs text-gray-400 hover:text-red-600 transition-colors"
                  >
                    Re-extract
                  </button>
                </div>

                {groupedRequirements.map((g) => (
                  <RequirementCategoryGroup key={g.category} category={g.category} requirements={g.requirements} />
                ))}
              </ReviewPanel>
            )}
          </>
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
                  onClick={extract}
                  className="px-4 py-2 bg-blue-600 text-white rounded-lg text-sm hover:bg-blue-700 transition-colors"
                >
                  Retry
                </button>
              </>
            )}
          </div>
        ) : (
          <div className="text-center py-20 bg-white rounded-xl border border-gray-200">
            <p className="text-gray-500 mb-2">No requirements extracted yet.</p>
            <p className="text-xs text-gray-400 mb-6">
              This will use Claude to analyze your product description and files, extracting structured requirements.
            </p>
            <button
              onClick={extract}
              className="px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 transition-colors"
            >
              Extract Requirements
            </button>
          </div>
        )}
      </div>
    </div>
  )
}
