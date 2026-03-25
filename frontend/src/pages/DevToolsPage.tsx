import { useState, useEffect } from 'react'
import Header from '../components/layout/Header'
import { devToolsApi } from '../api/devToolsApi'

export default function DevToolsPage() {
  const [claudeEnabled, setClaudeEnabled] = useState(true)
  const [loading, setLoading] = useState(true)
  const [toggling, setToggling] = useState(false)

  useEffect(() => {
    devToolsApi.getClaudeToggle()
      .then((res) => setClaudeEnabled(res.data.enabled))
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [])

  const handleToggle = async () => {
    const newState = !claudeEnabled

    if (newState) {
      const confirmed = window.confirm(
        'Enabling Claude will allow real API calls. ' +
        'This will use your API key and charges will apply to your Anthropic account. Continue?'
      )
      if (!confirmed) return
    }

    setToggling(true)
    try {
      const res = await devToolsApi.setClaudeToggle(newState)
      setClaudeEnabled(res.data.enabled)
    } catch {
      // ignore
    } finally {
      setToggling(false)
    }
  }

  return (
    <div>
      <Header title="Dev Tools" />
      <div className="p-8">
        <div className="bg-white rounded-xl border border-gray-200 p-6 max-w-xl">
          <h3 className="text-lg font-semibold text-gray-900 mb-4">Claude API</h3>

          {loading ? (
            <p className="text-gray-500 text-sm">Loading...</p>
          ) : (
            <>
              <div className="flex items-center justify-between mb-4">
                <div>
                  <p className="text-sm font-medium text-gray-700">Claude API</p>
                  <p className="text-xs text-gray-400 mt-0.5">
                    Turn off to prevent all Claude API calls. Turn on when you need agent features.
                  </p>
                </div>
                <button
                  onClick={handleToggle}
                  disabled={toggling}
                  className={`relative inline-flex h-6 w-11 items-center rounded-full transition-colors ${
                    claudeEnabled ? 'bg-green-500' : 'bg-gray-300'
                  } ${toggling ? 'opacity-50' : ''}`}
                >
                  <span
                    className={`inline-block h-4 w-4 rounded-full bg-white transition-transform ${
                      claudeEnabled ? 'translate-x-6' : 'translate-x-1'
                    }`}
                  />
                </button>
              </div>

              <div className={`rounded-lg p-3 text-sm ${
                claudeEnabled
                  ? 'bg-green-50 border border-green-200 text-green-800'
                  : 'bg-yellow-50 border border-yellow-200 text-yellow-800'
              }`}>
                {claudeEnabled
                  ? 'Claude API is ON. Agent features (generate, revise) will call Claude and charges apply to your Anthropic account.'
                  : 'Claude API is OFF. Agent features are disabled. No API calls will be made and no charges will apply.'}
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  )
}
