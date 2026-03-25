import { memo } from 'react'
import { Handle, Position } from '@xyflow/react'
import type { NodeProps } from '@xyflow/react'

interface TicketNodeData {
  label: string
  isCritical: boolean
  direction: 'TB' | 'LR'
  [key: string]: unknown
}

function TicketNodeComponent({ data }: NodeProps) {
  const { label, isCritical, direction } = data as TicketNodeData
  const isLR = direction === 'LR'

  return (
    <div
      className={`px-3 py-2 rounded-lg border-2 text-center cursor-pointer transition-all duration-150 hover:scale-105 hover:shadow-md ${
        isCritical
          ? 'border-orange-400 bg-orange-50 shadow-sm shadow-orange-100'
          : 'border-gray-300 bg-white shadow-sm'
      }`}
      style={{ minWidth: isLR ? 130 : 120 }}
    >
      <Handle
        type="target"
        position={isLR ? Position.Left : Position.Top}
        className="!w-2 !h-2 !bg-gray-400 !border-0"
      />
      <span className={`font-mono text-xs font-bold ${isCritical ? 'text-orange-700' : 'text-blue-700'}`}>
        {label}
      </span>
      <Handle
        type="source"
        position={isLR ? Position.Right : Position.Bottom}
        className="!w-2 !h-2 !bg-gray-400 !border-0"
      />
    </div>
  )
}

export default memo(TicketNodeComponent)
