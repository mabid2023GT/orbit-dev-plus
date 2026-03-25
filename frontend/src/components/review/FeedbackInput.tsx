import { useState } from 'react'

interface FeedbackInputProps {
  onSubmit: (feedback: string) => Promise<void> | void
  loading: boolean
}

export default function FeedbackInput({ onSubmit, loading }: FeedbackInputProps) {
  const [feedback, setFeedback] = useState('')

  const trimmedLength = feedback.trim().length
  const isReady = trimmedLength >= 10
  const remaining = 10 - feedback.length

  const handleSubmit = async () => {
    if (isReady) {
      const text = feedback.trim()
      try {
        await onSubmit(text)
        setFeedback('')
      } catch {
        // Keep feedback text so user doesn't lose it on failure
      }
    }
  }

  return (
    <div>
      <label className="block text-sm font-medium text-gray-700 mb-1.5">
        Describe what you'd like to change <span className="text-gray-400 font-normal">(minimum 10 characters)</span>
      </label>
      <textarea
        value={feedback}
        onChange={(e) => setFeedback(e.target.value)}
        placeholder="e.g. Add a password reset story, split the auth epic into two..."
        rows={3}
        className="w-full px-4 py-3 border border-gray-300 rounded-lg text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent"
      />
      <div className="flex items-center justify-between mt-2">
        {feedback.length === 0 ? (
          <span className="text-xs text-gray-400">Type your feedback above</span>
        ) : !isReady ? (
          <span className="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium bg-amber-50 text-amber-700 border border-amber-200">
            {remaining} more character{remaining !== 1 ? 's' : ''} needed
          </span>
        ) : (
          <span className="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium bg-green-50 text-green-700 border border-green-200">
            &#10003; Ready to submit
          </span>
        )}
        <button
          onClick={handleSubmit}
          disabled={!isReady || loading}
          title={!isReady ? 'Type at least 10 characters to submit feedback' : undefined}
          className="px-4 py-2 bg-gray-700 text-white rounded-lg text-sm font-medium hover:bg-gray-800 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
        >
          {loading ? 'Submitting...' : 'Submit Feedback'}
        </button>
      </div>
    </div>
  )
}
