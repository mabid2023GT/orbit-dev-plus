import { useState, useMemo, useRef, useEffect, useCallback } from 'react'
import TicketTooltip from './TicketTooltip'
import type { DependencyEdgeDto, TicketDetailDto, QueueEntryDto } from '../../types/planner'

interface DependencyGraphProps {
  edges: DependencyEdgeDto[]
  criticalPath: string[]
  ticketDetails: Record<string, TicketDetailDto>
  queue: QueueEntryDto[]
}

// Layout
const NODE_R = 10
const STAGE_SPACING = 90
const BRANCH_SPACING = 38
const STAGGER_X = 14
const PAD_L = 50
const PAD_T = 50

// Colors
const EDGE_COLOR = '#6366f1'
const EDGE_CRIT_COLOR = '#ef4444'
const NODE_COLOR = '#3b82f6'
const NODE_CRIT_COLOR = '#ef4444'
const NODE_CRIT_RING = '#f97316'
const SELECTED_RING = '#3b82f6'
const PATH_HIGHLIGHT = '#22c55e'  // green for selected node path

function computeLevels(nodeIds: Set<string>, edges: DependencyEdgeDto[]): Map<string, number> {
  const outgoing = new Map<string, string[]>()
  const inDeg = new Map<string, number>()
  for (const id of nodeIds) { outgoing.set(id, []); inDeg.set(id, 0) }
  for (const e of edges) {
    if (!nodeIds.has(e.from) || !nodeIds.has(e.to)) continue
    outgoing.get(e.to)!.push(e.from)
    inDeg.set(e.from, (inDeg.get(e.from) ?? 0) + 1)
  }
  const level = new Map<string, number>()
  const q: string[] = []
  for (const id of nodeIds) { if ((inDeg.get(id) ?? 0) === 0) { level.set(id, 0); q.push(id) } }
  while (q.length > 0) {
    const cur = q.shift()!
    for (const next of outgoing.get(cur) ?? []) {
      const nl = (level.get(cur) ?? 0) + 1
      if (nl > (level.get(next) ?? 0)) level.set(next, nl)
      inDeg.set(next, (inDeg.get(next) ?? 0) - 1)
      if (inDeg.get(next) === 0) q.push(next)
    }
  }
  for (const id of nodeIds) { if (!level.has(id)) level.set(id, 0) }
  return level
}

interface NodePos { x: number; y: number; isCritical: boolean; level: number }

export default function DependencyGraph({ edges, criticalPath, ticketDetails, queue }: DependencyGraphProps) {
  const containerRef = useRef<HTMLDivElement>(null)
  const [hovered, setHovered] = useState<{ ticket: TicketDetailDto; x: number; y: number } | null>(null)
  const [showCritOnly, setShowCritOnly] = useState(false)
  const [isFullscreen, setIsFullscreen] = useState(false)
  const [selectedNode, setSelectedNode] = useState<string | null>(null)
  const [tx, setTx] = useState({ x: 0, y: 0, s: 1 })
  const [dragging, setDragging] = useState(false)
  const drag0 = useRef({ mx: 0, my: 0, tx: 0, ty: 0 })

  const critSet = useMemo(() => new Set(criticalPath), [criticalPath])

  // Adjacency: prerequisites (who must finish before me) and dependents (who waits for me)
  const { prereqs, dependents } = useMemo(() => {
    const pre = new Map<string, Set<string>>()  // node → set of nodes it depends on
    const dep = new Map<string, Set<string>>()  // node → set of nodes that depend on it
    for (const e of edges) {
      // e.from depends on e.to
      if (!pre.has(e.from)) pre.set(e.from, new Set())
      pre.get(e.from)!.add(e.to)
      if (!dep.has(e.to)) dep.set(e.to, new Set())
      dep.get(e.to)!.add(e.from)
    }
    return { prereqs: pre, dependents: dep }
  }, [edges])

  // Walk full chain: all ancestors + all descendants of selected node
  const selectedPath = useMemo(() => {
    if (!selectedNode) return null
    const ancestors = new Set<string>()
    const descendants = new Set<string>()

    // BFS backwards (prerequisites)
    const bq: string[] = [selectedNode]
    while (bq.length > 0) {
      const cur = bq.shift()!
      for (const p of prereqs.get(cur) ?? []) {
        if (!ancestors.has(p)) { ancestors.add(p); bq.push(p) }
      }
    }

    // BFS forwards (dependents)
    const fq: string[] = [selectedNode]
    while (fq.length > 0) {
      const cur = fq.shift()!
      for (const d of dependents.get(cur) ?? []) {
        if (!descendants.has(d)) { descendants.add(d); fq.push(d) }
      }
    }

    const allInPath = new Set([selectedNode, ...ancestors, ...descendants])
    // Edges that connect nodes in the path
    const pathEdges = new Set<number>()
    edges.forEach((e, i) => {
      if (allInPath.has(e.from) && allInPath.has(e.to)) pathEdges.add(i)
    })

    return { ancestors, descendants, allInPath, pathEdges }
  }, [selectedNode, prereqs, dependents, edges])

  // Layout
  const { positions, w, h, maxLvl } = useMemo(() => {
    const ids = new Set<string>()
    edges.forEach((e) => { ids.add(e.from); ids.add(e.to) })
    queue.forEach((e) => ids.add(e.ticketDisplayId))
    if (ids.size === 0) return { positions: new Map<string, NodePos>(), w: 0, h: 0, maxLvl: 0, maxPar: 0 }

    const lvls = computeLevels(ids, edges)
    const groups = new Map<number, string[]>()
    let ml = 0
    for (const [id, l] of lvls) { ml = Math.max(ml, l); if (!groups.has(l)) groups.set(l, []); groups.get(l)!.push(id) }

    const pos = new Map<string, NodePos>()
    let mp = 0
    for (let l = 0; l <= ml; l++) {
      const g = groups.get(l) ?? []
      mp = Math.max(mp, g.length)
      const crit = g.filter((id) => critSet.has(id))
      const rest = g.filter((id) => !critSet.has(id))
      rest.sort((a, b) => (ticketDetails[a]?.epicDisplayId ?? '').localeCompare(ticketDetails[b]?.epicDisplayId ?? ''))
      const above: string[] = [], below: string[] = []
      for (let i = 0; i < rest.length; i++) { if (i % 2 === 0) above.push(rest[i]); else below.push(rest[i]) }
      const arranged = [...above.reverse(), ...crit, ...below]
      const centerIdx = above.length
      for (let i = 0; i < arranged.length; i++) {
        const id = arranged[i], isCrit = critSet.has(id)
        const branchOff = (i - centerIdx) * BRANCH_SPACING
        const stagger = isCrit ? 0 : Math.abs(i - centerIdx) * STAGGER_X * (i < centerIdx ? -0.3 : 0.3)
        pos.set(id, {
          x: PAD_L + l * STAGE_SPACING + stagger,
          y: PAD_T + (ml > 0 ? (mp * BRANCH_SPACING) / 2 : 0) + branchOff,
          isCritical: isCrit,
          level: l,
        })
      }
    }
    const xs = Array.from(pos.values()).map((p) => p.x)
    const ys = Array.from(pos.values()).map((p) => p.y)
    return { positions: pos, w: Math.max(...xs) + PAD_L + 40, h: Math.max(...ys) - Math.min(...ys) + PAD_T * 2 + 40, maxLvl: ml }
  }, [edges, queue, critSet, ticketDetails])

  const yShift = useMemo(() => {
    const ys = Array.from(positions.values()).map((p) => p.y)
    return ys.length === 0 ? 0 : PAD_T - Math.min(...ys)
  }, [positions])

  const epicLegend = useMemo(() => {
    const m = new Map<string, { title: string; color: string }>()
    for (const e of queue) {
      const d = ticketDetails[e.ticketDisplayId]
      const eid = d?.epicDisplayId ?? '__other__'
      if (!m.has(eid)) m.set(eid, { title: d?.epicTitle ?? 'Other', color: epicColor(eid) })
    }
    return Array.from(m.entries()).map(([id, v]) => ({ id, ...v }))
  }, [queue, ticketDetails])

  // Zoom / Pan
  const onWheel = useCallback((e: React.WheelEvent) => {
    e.preventDefault()
    const d = e.deltaY > 0 ? 0.9 : 1.1
    setTx((t) => {
      const ns = Math.max(0.04, Math.min(5, t.s * d))
      const r = containerRef.current?.getBoundingClientRect()
      if (!r) return { ...t, s: ns }
      const cx = e.clientX - r.left, cy = e.clientY - r.top
      return { s: ns, x: cx - (cx - t.x) * (ns / t.s), y: cy - (cy - t.y) * (ns / t.s) }
    })
  }, [])

  const onMD = useCallback((e: React.MouseEvent) => {
    if (e.button !== 0) return; setDragging(true)
    drag0.current = { mx: e.clientX, my: e.clientY, tx: tx.x, ty: tx.y }
  }, [tx])

  useEffect(() => {
    if (!dragging) return
    const mv = (e: MouseEvent) => setTx((t) => ({ ...t, x: drag0.current.tx + e.clientX - drag0.current.mx, y: drag0.current.ty + e.clientY - drag0.current.my }))
    const up = () => setDragging(false)
    window.addEventListener('mousemove', mv); window.addEventListener('mouseup', up)
    return () => { window.removeEventListener('mousemove', mv); window.removeEventListener('mouseup', up) }
  }, [dragging])

  const fitView = useCallback(() => {
    const c = containerRef.current; if (!c || w === 0) return
    const cw = c.clientWidth, ch = c.clientHeight, totalH = h + yShift
    const s = Math.min(cw / w, ch / totalH, 1) * 0.88
    setTx({ s, x: (cw - w * s) / 2, y: (ch - totalH * s) / 2 })
  }, [w, h, yShift])

  useEffect(() => { fitView() }, [fitView])

  // Fullscreen toggle
  const toggleFullscreen = useCallback(() => {
    setIsFullscreen((f) => !f)
    // Re-fit after transition
    setTimeout(() => fitView(), 50)
  }, [fitView])

  // ESC to exit fullscreen / deselect node
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (selectedNode) setSelectedNode(null)
        else if (isFullscreen) setIsFullscreen(false)
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [isFullscreen, selectedNode])

  // Re-fit when entering/exiting fullscreen
  useEffect(() => { setTimeout(() => fitView(), 100) }, [isFullscreen, fitView])

  const handleNodeClick = useCallback((id: string) => {
    setSelectedNode((prev) => prev === id ? null : id)
    setShowCritOnly(false) // clear critical filter on select
  }, [])

  if (queue.length === 0) return (
    <div className="p-6 bg-gray-50 border border-gray-200 rounded-xl text-sm text-gray-500 text-center">
      No dependencies — all tasks independent.
    </div>
  )

  // Determine what's visible based on mode
  const isPathMode = !!selectedPath
  const isCritMode = showCritOnly && !isPathMode

  function nodeOpacity(id: string, isCrit: boolean): number {
    if (isPathMode) return selectedPath!.allInPath.has(id) ? 1 : 0.06
    if (isCritMode) return isCrit ? 1 : 0.08
    return 1
  }
  function edgeOpacity(i: number, isCritEdge: boolean): number {
    if (isPathMode) return selectedPath!.pathEdges.has(i) ? 0.9 : 0.03
    if (isCritMode) return isCritEdge ? 0.9 : 0.03
    return isCritEdge ? 0.9 : 0.35
  }
  function edgeColor(i: number, isCritEdge: boolean): string {
    if (isPathMode && selectedPath!.pathEdges.has(i)) return PATH_HIGHLIGHT
    return isCritEdge ? EDGE_CRIT_COLOR : EDGE_COLOR
  }
  function edgeWidth(i: number, isCritEdge: boolean): number {
    if (isPathMode && selectedPath!.pathEdges.has(i)) return 2.5
    return isCritEdge ? 2.5 : 1.2
  }
  function nodeRingColor(id: string): string | null {
    if (!isPathMode) return null
    if (id === selectedNode) return SELECTED_RING
    if (selectedPath!.ancestors.has(id)) return '#f59e0b'  // amber for prerequisites
    if (selectedPath!.descendants.has(id)) return PATH_HIGHLIGHT  // green for dependents
    return null
  }

  // Edge SVGs
  const edgeSvg = edges.map((e, i) => {
    const a = positions.get(e.to), b = positions.get(e.from)
    if (!a || !b) return null
    const isCrit = critSet.has(e.from) && critSet.has(e.to)
    const ax = a.x, ay = a.y + yShift, bx = b.x, by = b.y + yShift
    const dx = bx - ax, cx = Math.max(dx * 0.4, 20)
    const d = `M${ax},${ay} C${ax + cx},${ay} ${bx - cx},${by} ${bx},${by}`
    return <path key={i} d={d} fill="none"
      stroke={edgeColor(i, isCrit)} strokeWidth={edgeWidth(i, isCrit)}
      opacity={edgeOpacity(i, isCrit)}
      markerEnd={isPathMode && selectedPath!.pathEdges.has(i) ? 'url(#ap)' : isCrit ? 'url(#ac)' : 'url(#an)'}
      style={{ transition: 'opacity 0.2s' }}
    />
  })

  // Critical path spine
  const spine = (() => {
    if (criticalPath.length < 2 || isPathMode) return null
    const pts = criticalPath.map((id) => positions.get(id)).filter(Boolean) as NodePos[]
    if (pts.length < 2) return null
    let d = `M${pts[0].x},${pts[0].y + yShift}`
    for (let i = 1; i < pts.length; i++) {
      const p = pts[i - 1], c = pts[i]
      const dx = c.x - p.x, cx = Math.max(dx * 0.4, 20)
      d += ` C${p.x + cx},${p.y + yShift} ${c.x - cx},${c.y + yShift} ${c.x},${c.y + yShift}`
    }
    return <path d={d} fill="none" stroke={EDGE_CRIT_COLOR} strokeWidth={4} opacity={0.15} strokeLinecap="round" />
  })()

  // Selected node info panel (in fullscreen)
  const selectedDetail = selectedNode ? ticketDetails[selectedNode] : null
  const preList = selectedNode ? Array.from(prereqs.get(selectedNode) ?? []) : []
  const depList = selectedNode ? Array.from(dependents.get(selectedNode) ?? []) : []

  const wrapperClass = isFullscreen
    ? 'fixed inset-0 z-[9998] bg-white flex flex-col p-4 gap-3'
    : 'space-y-3'

  return (
    <div className={wrapperClass}>
      {/* Header */}
      <div className="flex items-center justify-between flex-wrap gap-2">
        <h3 className={`font-semibold text-gray-700 ${isFullscreen ? 'text-base' : 'text-sm'}`}>
          Dependency Flow
          <span className="ml-2 font-normal text-gray-400">
            {positions.size} tasks &middot; {edges.length} deps &middot; {maxLvl + 1} stages
          </span>
        </h3>
        <span className="text-[11px] text-gray-400 italic">Scroll to zoom &middot; Drag to pan &middot; Click node to trace path</span>
      </div>

      {/* Critical path banner */}
      {!isPathMode && criticalPath.length > 0 && (
        <div className="px-4 py-2.5 bg-gradient-to-r from-red-50 to-orange-50 border border-red-200 rounded-xl flex-shrink-0">
          <span className="text-xs font-semibold text-red-700">Critical Path ({criticalPath.length}): </span>
          <span className="text-xs text-red-600 font-mono">{criticalPath.join(' → ')}</span>
        </div>
      )}

      {/* Selected node info panel */}
      {isPathMode && selectedDetail && (
        <div className="px-4 py-3 bg-gradient-to-r from-blue-50 to-green-50 border border-blue-200 rounded-xl flex-shrink-0">
          <div className="flex items-center gap-3 flex-wrap">
            <span className="font-mono text-sm font-bold text-blue-700">{selectedNode}</span>
            <span className="text-sm text-gray-700">{selectedDetail.title}</span>
          </div>
          <div className="flex items-center gap-6 mt-1.5 text-xs">
            <div>
              <span className="font-semibold text-amber-700">Prerequisites ({preList.length}): </span>
              <span className="font-mono text-amber-600">{preList.length > 0 ? preList.join(', ') : 'none'}</span>
            </div>
            <div>
              <span className="font-semibold text-green-700">Dependents ({depList.length}): </span>
              <span className="font-mono text-green-600">{depList.length > 0 ? depList.join(', ') : 'none'}</span>
            </div>
          </div>
        </div>
      )}

      {/* Legend */}
      <div className="flex items-center gap-3 flex-wrap px-1 flex-shrink-0">
        <div className="flex items-center gap-1.5">
          <span className="w-3 h-3 rounded-full border-2 border-orange-400 flex-shrink-0" style={{ background: NODE_CRIT_COLOR }} />
          <span className="text-[10px] font-semibold text-red-700">Critical</span>
        </div>
        {isPathMode && <>
          <div className="flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full border-2 border-amber-400 flex-shrink-0" style={{ background: '#fbbf24' }} />
            <span className="text-[10px] font-semibold text-amber-700">Before (prereqs)</span>
          </div>
          <div className="flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full border-2 border-green-400 flex-shrink-0" style={{ background: PATH_HIGHLIGHT }} />
            <span className="text-[10px] font-semibold text-green-700">After (dependents)</span>
          </div>
        </>}
        <span className="text-gray-300">|</span>
        {epicLegend.map((ep) => (
          <div key={ep.id} className="flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full flex-shrink-0" style={{ background: ep.color }} />
            <span className="text-[10px] text-gray-500 truncate max-w-[120px]">{ep.title}</span>
          </div>
        ))}
        <span className="ml-auto text-[10px] text-gray-400 italic">Click a node to see its full path</span>
      </div>

      {/* Canvas */}
      <div ref={containerRef}
        className={`border border-gray-200 rounded-xl overflow-hidden bg-white relative select-none ${isFullscreen ? 'flex-1' : 'h-[500px]'}`}
        onWheel={onWheel} onMouseDown={onMD}
        style={{ cursor: dragging ? 'grabbing' : 'grab' }}>

        <svg width="100%" height="100%" className="absolute inset-0">
          <defs>
            <marker id="an" viewBox="0 0 10 10" refX="10" refY="5" markerWidth="5" markerHeight="5" orient="auto">
              <path d="M0,0 L10,5 L0,10z" fill={EDGE_COLOR} />
            </marker>
            <marker id="ac" viewBox="0 0 10 10" refX="10" refY="5" markerWidth="6" markerHeight="6" orient="auto">
              <path d="M0,0 L10,5 L0,10z" fill={EDGE_CRIT_COLOR} />
            </marker>
            <marker id="ap" viewBox="0 0 10 10" refX="10" refY="5" markerWidth="6" markerHeight="6" orient="auto">
              <path d="M0,0 L10,5 L0,10z" fill={PATH_HIGHLIGHT} />
            </marker>
          </defs>

          <g transform={`translate(${tx.x},${tx.y}) scale(${tx.s})`}>
            {Array.from({ length: maxLvl + 1 }, (_, i) => (
              <text key={`s${i}`} x={PAD_L + i * STAGE_SPACING} y={yShift + 16} textAnchor="middle"
                fontSize={9} fill="#6366f1" fontWeight={700} opacity={0.55}>Stage {i + 1}</text>
            ))}

            {spine}
            {edgeSvg}

            {Array.from(positions.entries()).map(([id, p]) => {
              const py = p.y + yShift
              const op = nodeOpacity(id, p.isCritical)
              const ring = nodeRingColor(id)
              const isSelected = id === selectedNode

              return (
                <g key={id} opacity={op} style={{ transition: 'opacity 0.2s' }}
                  className="cursor-pointer"
                  onMouseEnter={(ev) => { const d = ticketDetails[id]; if (d) setHovered({ ticket: d, x: ev.clientX, y: ev.clientY }) }}
                  onMouseLeave={() => setHovered(null)}
                  onClick={(e) => { e.stopPropagation(); handleNodeClick(id) }}>

                  {ring && <circle cx={p.x} cy={py} r={NODE_R + 5} fill="none" stroke={ring} strokeWidth={3} opacity={0.7} />}
                  {p.isCritical && !ring && <circle cx={p.x} cy={py} r={NODE_R + 4} fill="none" stroke={NODE_CRIT_RING} strokeWidth={2.5} opacity={0.6} />}
                  {isSelected && <circle cx={p.x} cy={py} r={NODE_R + 8} fill="none" stroke={SELECTED_RING} strokeWidth={2} opacity={0.4}>
                    <animate attributeName="r" values={`${NODE_R + 6};${NODE_R + 12};${NODE_R + 6}`} dur="1.5s" repeatCount="indefinite" />
                    <animate attributeName="opacity" values="0.5;0.1;0.5" dur="1.5s" repeatCount="indefinite" />
                  </circle>}

                  <circle cx={p.x} cy={py} r={NODE_R}
                    fill={p.isCritical ? NODE_CRIT_COLOR : NODE_COLOR}
                    stroke="white" strokeWidth={2} />
                  <text x={p.x} y={py - NODE_R - 6} textAnchor="middle"
                    fontSize={7.5} fontFamily="monospace"
                    fontWeight={p.isCritical ? 800 : 600}
                    fill={p.isCritical ? '#991b1b' : '#1e40af'}>
                    {id}
                  </text>
                </g>
              )
            })}
          </g>
        </svg>

        {/* ── Floating Toolbar (bottom-left) ── */}
        <div className="absolute bottom-4 left-4 flex items-center gap-1.5 bg-white/90 backdrop-blur-sm border border-gray-200 rounded-2xl shadow-lg px-2 py-1.5">
          {/* Zoom out */}
          <button onClick={() => setTx((t) => ({ ...t, s: Math.max(0.04, t.s * 0.7) }))}
            title="Zoom out"
            className="w-9 h-9 flex items-center justify-center rounded-xl text-gray-500 hover:bg-gray-100 hover:text-gray-800 transition-colors">
            <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}><path strokeLinecap="round" d="M5 12h14" /></svg>
          </button>
          {/* Zoom in */}
          <button onClick={() => setTx((t) => ({ ...t, s: Math.min(5, t.s * 1.3) }))}
            title="Zoom in"
            className="w-9 h-9 flex items-center justify-center rounded-xl text-gray-500 hover:bg-gray-100 hover:text-gray-800 transition-colors">
            <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}><path strokeLinecap="round" d="M12 5v14M5 12h14" /></svg>
          </button>

          <div className="w-px h-6 bg-gray-200" />

          {/* Critical path toggle */}
          <button onClick={() => { setShowCritOnly(!showCritOnly); setSelectedNode(null) }}
            title={showCritOnly ? 'Show all nodes' : 'Highlight critical path'}
            className={`h-9 px-3 flex items-center gap-1.5 rounded-xl text-xs font-semibold transition-all ${
              showCritOnly
                ? 'bg-red-100 text-red-700 hover:bg-red-200'
                : 'text-gray-500 hover:bg-gray-100 hover:text-gray-800'
            }`}>
            <svg className="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}><path strokeLinecap="round" strokeLinejoin="round" d="M13 10V3L4 14h7v7l9-11h-7z" /></svg>
            {showCritOnly ? 'All' : 'Critical'}
          </button>

          {/* Clear selection */}
          {selectedNode && <>
            <div className="w-px h-6 bg-gray-200" />
            <button onClick={() => setSelectedNode(null)} title="Clear selection (ESC)"
              className="h-9 px-3 flex items-center gap-1.5 rounded-xl text-xs font-semibold bg-green-100 text-green-700 hover:bg-green-200 transition-all">
              <svg className="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}><path strokeLinecap="round" strokeLinejoin="round" d="M6 18L18 6M6 6l12 12" /></svg>
              Clear
            </button>
          </>}

          <div className="w-px h-6 bg-gray-200" />

          {/* Fullscreen toggle */}
          <button onClick={toggleFullscreen}
            title={isFullscreen ? 'Exit fullscreen (ESC)' : 'Fullscreen'}
            className="w-9 h-9 flex items-center justify-center rounded-xl text-gray-500 hover:bg-gray-100 hover:text-gray-800 transition-colors">
            {isFullscreen ? (
              <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}><path strokeLinecap="round" strokeLinejoin="round" d="M9 4v3a2 2 0 01-2 2H4M20 9h-3a2 2 0 01-2-2V4M15 20v-3a2 2 0 012-2h3M4 15h3a2 2 0 012 2v3" /></svg>
            ) : (
              <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}><path strokeLinecap="round" strokeLinejoin="round" d="M4 8V4h4M20 8V4h-4M4 16v4h4M20 16v4h-4" /><path strokeLinecap="round" d="M15 3l6 6M3 21l6-6M21 21l-6-6M3 3l6 6" /></svg>
            )}
          </button>
        </div>

        {/* ESC hint (fullscreen only) */}
        {isFullscreen && (
          <div className="absolute top-4 right-4 px-3 py-1.5 bg-black/60 backdrop-blur-sm text-white text-xs font-medium rounded-lg">
            ESC to exit fullscreen
          </div>
        )}

        {/* Zoom % indicator */}
        <div className="absolute bottom-4 right-4 px-2.5 py-1 bg-white/80 backdrop-blur-sm border border-gray-200 rounded-lg shadow-sm">
          <span className="text-[11px] font-mono text-gray-400">{Math.round(tx.s * 100)}%</span>
        </div>
      </div>

      {hovered && <TicketTooltip ticket={hovered.ticket} x={hovered.x} y={hovered.y} />}
    </div>
  )
}

// Epic colors
const EC = ['#3b82f6','#8b5cf6','#06b6d4','#10b981','#f59e0b','#ec4899','#6366f1','#14b8a6','#84cc16','#a855f7','#0ea5e9','#22c55e']
const ecCache = new Map<string, string>()
let ecIdx = 0
function epicColor(eid: string): string {
  if (!eid || eid === '__other__') return '#9ca3af'
  if (ecCache.has(eid)) return ecCache.get(eid)!
  const c = EC[ecIdx++ % EC.length]; ecCache.set(eid, c); return c
}
