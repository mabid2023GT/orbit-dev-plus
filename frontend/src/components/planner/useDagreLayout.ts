import dagre from 'dagre'
import type { Node, Edge } from '@xyflow/react'
import type { DependencyEdgeDto } from '../../types/planner'

const NODE_WIDTH_TB = 160
const NODE_HEIGHT_TB = 52
const NODE_WIDTH_LR = 180
const NODE_HEIGHT_LR = 44

export type LayoutDirection = 'TB' | 'LR'

export interface GraphLayoutResult {
  nodes: Node[]
  edges: Edge[]
}

export function computeDagreLayout(
  depEdges: DependencyEdgeDto[],
  criticalPath: string[],
  direction: LayoutDirection = 'LR'
): GraphLayoutResult {
  const criticalSet = new Set(criticalPath)
  const isLR = direction === 'LR'
  const nodeW = isLR ? NODE_WIDTH_LR : NODE_WIDTH_TB
  const nodeH = isLR ? NODE_HEIGHT_LR : NODE_HEIGHT_TB

  // Collect unique node IDs
  const nodeIds = new Set<string>()
  depEdges.forEach((e) => {
    nodeIds.add(e.from)
    nodeIds.add(e.to)
  })

  // Build dagre graph
  const g = new dagre.graphlib.Graph()
  g.setDefaultEdgeLabel(() => ({}))
  g.setGraph({
    rankdir: direction,
    nodesep: isLR ? 24 : 30,
    ranksep: isLR ? 50 : 60,
    marginx: 30,
    marginy: 30,
  })

  nodeIds.forEach((id) => {
    g.setNode(id, { width: nodeW, height: nodeH })
  })

  depEdges.forEach((e) => {
    g.setEdge(e.from, e.to)
  })

  dagre.layout(g)

  // Convert to React Flow nodes
  const nodes: Node[] = Array.from(nodeIds).map((id) => {
    const pos = g.node(id)
    return {
      id,
      position: { x: pos.x - nodeW / 2, y: pos.y - nodeH / 2 },
      data: { label: id, isCritical: criticalSet.has(id), direction },
      type: 'ticketNode',
    }
  })

  // Convert to React Flow edges
  const edges: Edge[] = depEdges.map((e, i) => {
    const isCritical = criticalSet.has(e.from) && criticalSet.has(e.to)
    return {
      id: `e-${i}`,
      source: e.from,
      target: e.to,
      animated: isCritical,
      style: {
        stroke: isCritical ? '#f97316' : '#d1d5db',
        strokeWidth: isCritical ? 2.5 : 1,
      },
      markerEnd: { type: 'arrowclosed' as const, color: isCritical ? '#f97316' : '#9ca3af' },
      data: { reason: e.reason },
    }
  })

  return { nodes, edges }
}
