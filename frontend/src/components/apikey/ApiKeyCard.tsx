import type { ApiKey } from '../../types/apiKey'

interface ApiKeyCardProps {
  apiKey: ApiKey
  onDisconnect?: (id: number) => void
  onReconnect?: (id: number) => void
  disconnectDisabled?: boolean
  reconnectDisabled?: boolean
  disabledMessage?: string
}

export default function ApiKeyCard({
  apiKey,
  onDisconnect,
  onReconnect,
  disconnectDisabled,
  reconnectDisabled,
  disabledMessage,
}: ApiKeyCardProps) {
  const statusColors: Record<string, string> = {
    ACTIVE: 'bg-green-100 text-green-800',
    DISCONNECTED: 'bg-yellow-100 text-yellow-800',
    REVOKED: 'bg-red-100 text-red-800',
  }

  const formatDate = (dateStr: string | null) => {
    if (!dateStr) return null
    return new Date(dateStr).toLocaleDateString('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
    })
  }

  return (
    <div className="border border-gray-200 rounded-lg p-4">
      <div className="flex items-center justify-between mb-3">
        <div className="flex items-center gap-3">
          <span className="font-mono text-sm text-gray-700">{apiKey.keyHint}</span>
          <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${statusColors[apiKey.status]}`}>
            {apiKey.status}
          </span>
          <span className="text-xs text-gray-400">{apiKey.provider}</span>
        </div>
      </div>

      <div className="space-y-1 text-xs text-gray-500">
        <p>Connected: {formatDate(apiKey.connectedAt)}</p>
        {apiKey.firstUsedAt && <p>First used: {formatDate(apiKey.firstUsedAt)}</p>}
        {apiKey.disconnectedAt && <p>Disconnected: {formatDate(apiKey.disconnectedAt)}</p>}
      </div>

      <div className="mt-3">
        {apiKey.status === 'ACTIVE' && onDisconnect && (
          <button
            onClick={() => onDisconnect(apiKey.id)}
            disabled={disconnectDisabled}
            className="px-3 py-1.5 text-xs font-medium text-red-600 border border-red-200 rounded-lg hover:bg-red-50 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
          >
            Disconnect
          </button>
        )}
        {apiKey.status === 'DISCONNECTED' && onReconnect && (
          <button
            onClick={() => onReconnect(apiKey.id)}
            disabled={reconnectDisabled}
            className="px-3 py-1.5 text-xs font-medium text-blue-600 border border-blue-200 rounded-lg hover:bg-blue-50 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
          >
            Reconnect
          </button>
        )}
        {apiKey.status === 'REVOKED' && (
          <span className="text-xs text-gray-400">Key revoked — no actions available</span>
        )}
        {disabledMessage && (disconnectDisabled || reconnectDisabled) && (
          <p className="mt-2 text-xs text-amber-600">{disabledMessage}</p>
        )}
      </div>
    </div>
  )
}
