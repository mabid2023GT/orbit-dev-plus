import { useState, useEffect, useCallback } from 'react'
import { apiKeyApi } from '../api/apiKeyApi'
import type { ApiKey, ValidationCheck } from '../types/apiKey'
import ApiKeyCard from '../components/apikey/ApiKeyCard'
import DisconnectDialog from '../components/apikey/DisconnectDialog'
import Header from '../components/layout/Header'

export default function SettingsPage() {
  const [inputKey, setInputKey] = useState('')
  const [checks, setChecks] = useState<ValidationCheck[]>([])
  const [connecting, setConnecting] = useState(false)
  const [reconnecting, setReconnecting] = useState(false)
  const [keys, setKeys] = useState<ApiKey[]>([])
  const [hasActiveProcesses, setHasActiveProcesses] = useState(false)
  const [disconnectTarget, setDisconnectTarget] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)

  const activeKey = keys.find((k) => k.status === 'ACTIVE') ?? null
  const historyKeys = keys.filter((k) => k.status !== 'ACTIVE')

  const loadKeys = useCallback(async () => {
    try {
      const res = await apiKeyApi.listKeys()
      setKeys(res.data.data)
    } catch {
      // ignore
    }
  }, [])

  const checkProcesses = useCallback(async () => {
    try {
      const res = await apiKeyApi.getActiveProcesses()
      setHasActiveProcesses(res.data.data.hasActiveProcesses)
    } catch {
      // ignore
    }
  }, [])

  useEffect(() => {
    loadKeys()
    checkProcesses()
    const interval = setInterval(checkProcesses, 5000)
    return () => clearInterval(interval)
  }, [loadKeys, checkProcesses])

  const handleConnect = async () => {
    setConnecting(true)
    setChecks([])
    setError(null)
    try {
      const res = await apiKeyApi.connect(inputKey)
      setChecks(res.data.data.validationResult.checks)
      setInputKey('')
      await loadKeys()
    } catch (err: any) {
      const msg = err?.response?.data?.message || 'Connection failed'
      setError(msg)
      if (err?.response?.data?.details?.checks) {
        setChecks(err.response.data.details.checks)
      }
    } finally {
      setConnecting(false)
    }
  }

  const handleDisconnect = async () => {
    if (disconnectTarget === null) return
    setError(null)
    try {
      await apiKeyApi.disconnect(disconnectTarget)
      await loadKeys()
    } catch (err: any) {
      setError(err?.response?.data?.message || 'Disconnect failed')
    } finally {
      setDisconnectTarget(null)
    }
  }

  const handleReconnect = async (id: number) => {
    setReconnecting(true)
    setError(null)
    setChecks([])
    try {
      const res = await apiKeyApi.reconnect(id)
      setChecks(res.data.data.validationResult.checks)
      await loadKeys()
    } catch (err: any) {
      setError(err?.response?.data?.message || 'Reconnect failed')
    } finally {
      setReconnecting(false)
    }
  }

  const processGuardMessage = hasActiveProcesses
    ? 'You can disconnect and reconnect another key only once the running process is finished.'
    : undefined

  return (
    <div>
      <Header title="Settings" subtitle="Claude API Configuration" />
      <div className="p-8 max-w-2xl">

        {/* Connect Section */}
        <div className="bg-white rounded-xl border border-gray-200 p-6 mb-6">
          <h3 className="text-lg font-semibold text-gray-900 mb-4">Claude API Connection</h3>

          {activeKey ? (
            <p className="text-sm text-gray-500 mb-4">
              A key is already connected. Disconnect it before connecting a new one.
            </p>
          ) : null}

          <div className="mb-4">
            <input
              type="password"
              value={inputKey}
              onChange={(e) => setInputKey(e.target.value)}
              placeholder="sk-ant-api03-..."
              disabled={!!activeKey}
              className="w-full px-4 py-2.5 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent disabled:bg-gray-50 disabled:text-gray-400"
            />
          </div>

          <button
            onClick={handleConnect}
            disabled={!inputKey || connecting || !!activeKey}
            className="px-4 py-2 bg-blue-600 text-white rounded-lg text-sm font-medium hover:bg-blue-700 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
          >
            {connecting ? 'Connecting...' : 'Connect'}
          </button>

          {error && (
            <div className="mt-4 p-3 bg-red-50 border border-red-200 rounded-lg">
              <p className="text-sm text-red-700">{error}</p>
            </div>
          )}

          {checks.length > 0 && (
            <div className="mt-6 space-y-2">
              {checks.map((check) => (
                <div key={check.step} className="flex items-center gap-3 text-sm">
                  <span className={check.passed ? 'text-green-600' : 'text-red-500'}>
                    {check.passed ? '\u2713' : '\u2717'}
                  </span>
                  <span className="text-gray-700">
                    Step {check.step}: {check.name}
                  </span>
                  {check.message && (
                    <span className="text-gray-400 text-xs">&mdash; {check.message}</span>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Active Key */}
        {activeKey && (
          <div className="mb-6">
            <h3 className="text-sm font-semibold text-gray-500 uppercase tracking-wide mb-3">
              Connected Key
            </h3>
            <ApiKeyCard
              apiKey={activeKey}
              onDisconnect={(id) => setDisconnectTarget(id)}
              disconnectDisabled={hasActiveProcesses}
              disabledMessage={processGuardMessage}
            />
          </div>
        )}

        {/* Key History */}
        {historyKeys.length > 0 && (
          <div>
            <h3 className="text-sm font-semibold text-gray-500 uppercase tracking-wide mb-3">
              API Key History
            </h3>
            <div className="space-y-3">
              {historyKeys.map((key) => (
                <ApiKeyCard
                  key={key.id}
                  apiKey={key}
                  onReconnect={handleReconnect}
                  reconnectDisabled={!!activeKey || hasActiveProcesses || reconnecting}
                  disabledMessage={
                    activeKey
                      ? 'Disconnect the active key first'
                      : processGuardMessage
                  }
                />
              ))}
            </div>
          </div>
        )}
      </div>

      <DisconnectDialog
        open={disconnectTarget !== null}
        onConfirm={handleDisconnect}
        onCancel={() => setDisconnectTarget(null)}
      />
    </div>
  )
}
