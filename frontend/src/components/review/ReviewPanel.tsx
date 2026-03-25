import type { ReactNode } from 'react'
import FeedbackInput from './FeedbackInput'

interface ReviewPanelProps {
  children: ReactNode
  onFeedback: (feedback: string) => void
  onConfirm: () => void
  loading: boolean
  error: string | null
  onRetry?: () => void
}

export default function ReviewPanel({ children, onFeedback, onConfirm, loading, error, onRetry }: ReviewPanelProps) {
  return (
    <div>
      <div className="mb-6">{children}</div>

      {error && (
        <div className="mb-4 p-4 bg-red-50 border border-red-200 rounded-lg">
          <p className="text-sm text-red-800">{error}</p>
          {onRetry && (
            <button
              onClick={onRetry}
              className="mt-2 px-3 py-1.5 bg-red-600 text-white rounded text-sm hover:bg-red-700 transition-colors"
            >
              Retry
            </button>
          )}
        </div>
      )}

      <div className="border-t border-gray-200 pt-6">
        <h4 className="text-sm font-semibold text-gray-700 mb-3">Review</h4>
        <FeedbackInput onSubmit={onFeedback} loading={loading} />
        <div className="mt-4 flex justify-end">
          <button
            onClick={onConfirm}
            disabled={loading}
            className="px-6 py-2.5 bg-blue-600 text-white rounded-lg text-sm font-medium hover:bg-blue-700 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
          >
            {loading ? 'Processing...' : 'Confirm & Continue →'}
          </button>
        </div>
      </div>
    </div>
  )
}
