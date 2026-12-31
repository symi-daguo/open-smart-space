/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 自动回路规划（80% 降额 + 类型隔离）
 *
 * 计算口径（规格 B4）：
 * - 类型判定：显式 circuitType > pointType（1 照明 / 3 插座 / 6 空调）> deviceDomain
 *   （light→lighting, climate→ac）> 名称关键词；开关/传感器/面板/AP 等不作负载；
 * - 容量 = 额定电流 × 电压 × 降额系数（默认 10A/16A/20A，0.8，220V）；
 * - 类型顺序 lighting→socket→ac，同类型内按房间分组贪心装箱；超载/超限点位进 issues；
 * - 编辑函数全部为纯函数：返回新数组，不改入参；itemPower 由调用方按 itemId 传入重算。
 */

import type {
  Circuit,
  CircuitItemInput,
  CircuitPlanOptions,
  CircuitPlanResult,
  CircuitPlanSummary,
  CircuitSkippedItem,
  CircuitType
} from './types'

const TYPE_ORDER: CircuitType[] = ['lighting', 'socket', 'ac']

const TYPE_NAMES: Record<CircuitType, string> = {
  lighting: '照明',
  socket: '插座',
  ac: '空调'
}

const TYPE_PREFIX: Record<CircuitType, string> = {
  lighting: 'L',
  socket: 'S',
  ac: 'A'
}

const DEFAULT_OPTIONS: ResolvedOptions = {
  derate: 0.8,
  voltage: 220,
  breakers: { lighting: 10, socket: 16, ac: 20 },
  maxPoints: { lighting: 16, socket: 8, ac: 1 },
  defaultWatt: { lighting: 12, socket: 100, ac: 1500 }
}

const SKIPPED_REASON = '非负载设备（开关/传感器/面板/AP 等）'

export const CIRCUIT_DISCLAIMER =
  '本回路规划按 80% 降额系数、220 V 电压与类型隔离（照明/插座/空调分路）自动装箱；单点超载与超限点位已在回路中标注，最终回路划分、线径与保护器件请以正式电气设计与现场施工规范为准。'

const round1 = (v: number): number => Math.round(v * 10) / 10

function finiteNumber(n: unknown, fallback = 0): number {
  return typeof n === 'number' && Number.isFinite(n) ? n : fallback
}

interface ResolvedOptions {
  derate: number
  voltage: number
  breakers: Record<CircuitType, number>
  maxPoints: Record<CircuitType, number>
  defaultWatt: Record<CircuitType, number>
}

/** 合并选项：调用方覆盖默认值。 */
function resolveOptions(options?: CircuitPlanOptions): ResolvedOptions {
  return {
    derate: finiteNumber(options?.derate, DEFAULT_OPTIONS.derate),
    voltage: finiteNumber(options?.voltage, DEFAULT_OPTIONS.voltage),
    breakers: { ...DEFAULT_OPTIONS.breakers, ...(options?.breakers || {}) },
    maxPoints: { ...DEFAULT_OPTIONS.maxPoints, ...(options?.maxPoints || {}) },
    defaultWatt: { ...DEFAULT_OPTIONS.defaultWatt, ...(options?.defaultWatt || {}) }
  }
}

/** 容量 W = 额定电流 × 电压 × 降额系数。 */
export function capacityWFor(breakerA: number, voltage = 220, derate = 0.8): number {
  return breakerA * voltage * derate
}

/** 名称关键词 → 回路类型。 */
function classifyByName(name?: string | null): CircuitType | null {
  const text = (name || '').trim()
  if (!text) return null
  if (text.includes('空调')) return 'ac'
  if (text.includes('插座')) return 'socket'
  if (text.includes('灯') || text.includes('照明') || text.includes('射灯') || text.includes('筒灯') || text.includes('灯带')) {
    return 'lighting'
  }
  return null
}

/**
 * 点位 → 回路类型判定。
 * 优先级：显式 circuitType > pointType > deviceDomain > 名称关键词；都不匹配返回 null（不作负载）。
 */
export function classifyCircuitType(item: CircuitItemInput): CircuitType | null {
  if (item.circuitType === 'lighting' || item.circuitType === 'socket' || item.circuitType === 'ac') {
    return item.circuitType
  }
  const pt = item.pointType
  if (pt === 1) return 'lighting'
  if (pt === 3) return 'socket'
  if (pt === 6) return 'ac'
  if (pt === 9) return null // AP 不属于电力负载
  const domain = (item.deviceDomain || '').trim().toLowerCase()
  if (domain === 'light') return 'lighting'
  if (domain === 'climate') return 'ac'
  return classifyByName(item.productName)
}

interface ResolvedLoad {
  id: string
  type: CircuitType
  roomId: string
  roomName: string
  powerW: number
}

/** 计算单回路负载/使用率/issues；返回新对象，不改入参。 */
function recomputeCircuit(
  draft: Circuit,
  itemPower: Record<string, number>,
  options: ResolvedOptions
): Circuit {
  const capacity = capacityWFor(draft.breakerA, options.voltage, options.derate)
  let load = 0
  let singlePointOver = false
  for (const itemId of draft.itemIds) {
    const power = finiteNumber(itemPower[itemId], NaN)
    const resolved = Number.isFinite(power) && power > 0 ? power : options.defaultWatt[draft.type]
    load += resolved
    if (resolved > capacity) singlePointOver = true
  }
  const loadW = round1(load)
  const usagePct = capacity > 0 ? round1((loadW / capacity) * 100) : 0
  const issues: string[] = []
  if (loadW > capacity) issues.push(`负载 ${loadW.toFixed(1)} W 超过容量 ${round1(capacity).toFixed(1)} W`)
  if (singlePointOver) issues.push(`单点负载超过回路容量 ${round1(capacity).toFixed(1)} W`)
  if (draft.itemIds.length > draft.maxPoints) {
    issues.push(`点位数 ${draft.itemIds.length} 超过上限 ${draft.maxPoints}`)
  }
  return {
    ...draft,
    roomIds: [...draft.roomIds],
    roomNames: [...draft.roomNames],
    itemIds: [...draft.itemIds],
    loadW,
    capacityW: round1(capacity),
    usagePct,
    overloaded: loadW > capacity,
    issues
  }
}

/** 主入口：自动回路规划。 */
export function computeCircuits(items: CircuitItemInput[], options?: CircuitPlanOptions): CircuitPlanResult {
  const opts = resolveOptions(options)
  const loads: ResolvedLoad[] = []
  const skipped: CircuitSkippedItem[] = []

  for (const item of items) {
    const type = classifyCircuitType(item)
    if (!type) {
      skipped.push({ id: item.id, productName: item.productName, reason: SKIPPED_REASON })
      continue
    }
    const namedPower = finiteNumber(item.powerW, NaN)
    const powerW = Number.isFinite(namedPower) && namedPower > 0 ? namedPower : opts.defaultWatt[type]
    loads.push({
      id: item.id,
      type,
      roomId: item.roomId || '',
      roomName: item.roomName || '',
      powerW
    })
  }

  const circuits: Circuit[] = []
  const typeSeq: Record<CircuitType, number> = { lighting: 0, socket: 0, ac: 0 }

  for (const type of TYPE_ORDER) {
    const typeLoads = loads.filter((l) => l.type === type)
    // 按房间首次出现顺序分组
    const roomOrder: string[] = []
    const groups = new Map<string, ResolvedLoad[]>()
    for (const load of typeLoads) {
      const key = load.roomId || load.roomName || '未分组'
      if (!groups.has(key)) {
        groups.set(key, [])
        roomOrder.push(key)
      }
      groups.get(key)?.push(load)
    }

    const makeCircuit = (roomKey: string, roomName: string): Circuit => {
      typeSeq[type] += 1
      const seq = typeSeq[type]
      const breakerA = opts.breakers[type]
      const circuit: Circuit = {
        id: `${type}-${TYPE_PREFIX[type]}${seq}`,
        code: `${TYPE_PREFIX[type]}${seq}`,
        name: `${roomName || '未分组'}-${TYPE_NAMES[type]}回路${seq}`,
        type,
        typeName: TYPE_NAMES[type],
        breakerA,
        maxPoints: opts.maxPoints[type],
        roomIds: roomKey ? [roomKey] : [],
        roomNames: roomName ? [roomName] : [],
        itemIds: [],
        loadW: 0,
        capacityW: round1(capacityWFor(breakerA, opts.voltage, opts.derate)),
        usagePct: 0,
        overloaded: false,
        issues: []
      }
      circuits.push(circuit)
      return circuit
    }

    for (const roomKey of roomOrder) {
      const group = groups.get(roomKey) || []
      const roomName = group[0]?.roomName || ''
      let c: Circuit | null = null
      for (const load of group) {
        if (!c) c = makeCircuit(roomKey, roomName)
        const capacity = capacityWFor(c.breakerA, opts.voltage, opts.derate)
        const fits =
          c.itemIds.length === 0 ||
          (c.loadW + load.powerW <= capacity && c.itemIds.length + 1 <= c.maxPoints)
        if (!fits) c = makeCircuit(roomKey, roomName)
        c.itemIds.push(load.id)
        c.loadW = round1(c.loadW + load.powerW)
        if (roomKey && !c.roomIds.includes(roomKey)) c.roomIds.push(roomKey)
        if (roomName && !c.roomNames.includes(roomName)) c.roomNames.push(roomName)
      }
      c = null // 不同房间开新回路
    }
  }

  // 用 itemPower 视角重算一遍（规划期 power 已在 loads 中）
  const itemPower: Record<string, number> = {}
  for (const load of loads) itemPower[load.id] = load.powerW
  const recomputed = circuits.map((c) => recomputeCircuit(c, itemPower, opts))

  const summary: CircuitPlanSummary = {
    lightingLoadW: round1(recomputed.filter((c) => c.type === 'lighting').reduce((a, c) => a + c.loadW, 0)),
    socketLoadW: round1(recomputed.filter((c) => c.type === 'socket').reduce((a, c) => a + c.loadW, 0)),
    acLoadW: round1(recomputed.filter((c) => c.type === 'ac').reduce((a, c) => a + c.loadW, 0)),
    totalLoadW: round1(recomputed.reduce((a, c) => a + c.loadW, 0)),
    circuitCount: recomputed.length,
    overloadedCount: recomputed.filter((c) => c.overloaded).length
  }

  return {
    circuits: recomputed,
    skipped,
    summary,
    derate: opts.derate,
    voltage: opts.voltage,
    breakers: { ...opts.breakers },
    maxPoints: { ...opts.maxPoints },
    disclaimer: CIRCUIT_DISCLAIMER
  }
}

/** 按 id 查回路（返回副本索引）。 */
function findCircuit(circuits: Circuit[], circuitId: number | string): Circuit | undefined {
  return circuits.find((c) => c.id === circuitId || c.code === circuitId)
}

/**
 * 拆分回路：前 ceil(n/2) 留在原回路，其余进新回路。
 * 单点回路不允许拆，返回原样。新 id/code/name 取未占用最小正整数序号。
 */
export function splitCircuit(
  circuits: Circuit[],
  circuitId: string,
  itemPower: Record<string, number>,
  options?: CircuitPlanOptions
): Circuit[] {
  const opts = resolveOptions(options)
  const source = findCircuit(circuits, circuitId)
  if (!source || source.itemIds.length <= 1) return circuits.map((c) => ({ ...c }))

  const keepN = Math.ceil(source.itemIds.length / 2)
  const keptIds = source.itemIds.slice(0, keepN)
  const movedIds = source.itemIds.slice(keepN)

  let k = 1
  const occupied = new Set(circuits.map((c) => c.id))
  while (occupied.has(`${source.id}-s${k}`)) k += 1

  const kept: Circuit = recomputeCircuit(
    { ...source, itemIds: keptIds },
    itemPower,
    opts
  )
  const split: Circuit = recomputeCircuit(
    {
      ...source,
      id: `${source.id}-s${k}`,
      code: `${source.code}-${k}`,
      name: `${source.name}-拆分${k}`,
      itemIds: movedIds
    },
    itemPower,
    opts
  )

  return circuits.map((c) => (c.id === source.id ? kept : c)).concat(split)
}

/** 合并同类型回路：source 并入 target，source 删除。类型不同抛错。 */
export function mergeCircuits(
  circuits: Circuit[],
  targetId: string,
  sourceId: string,
  itemPower: Record<string, number>,
  options?: CircuitPlanOptions
): Circuit[] {
  const opts = resolveOptions(options)
  const target = findCircuit(circuits, targetId)
  const source = findCircuit(circuits, sourceId)
  if (!target || !source) return circuits.map((c) => ({ ...c }))
  if (target.type !== source.type) throw new Error('仅同类型回路可合并')

  const merged: Circuit = recomputeCircuit(
    {
      ...target,
      itemIds: [...target.itemIds, ...source.itemIds.filter((id) => !target.itemIds.includes(id))],
      roomIds: [...target.roomIds, ...source.roomIds.filter((id) => !target.roomIds.includes(id))],
      roomNames: [...target.roomNames, ...source.roomNames.filter((n) => !target.roomNames.includes(n))]
    },
    itemPower,
    opts
  )

  return circuits
    .filter((c) => c.id !== source.id)
    .map((c) => (c.id === target.id ? merged : { ...c }))
}

/** 移动点位：from 移除、to 加入；from 为空则删除。类型不同抛错。 */
export function moveCircuitItem(
  circuits: Circuit[],
  itemId: string,
  fromId: string,
  toId: string,
  itemPower: Record<string, number>,
  options?: CircuitPlanOptions
): Circuit[] {
  const opts = resolveOptions(options)
  const from = findCircuit(circuits, fromId)
  const to = findCircuit(circuits, toId)
  if (!from || !to) return circuits.map((c) => ({ ...c }))
  if (from.type !== to.type) throw new Error('仅同类型回路可移动点位')

  const fromIds = from.itemIds.filter((id) => id !== itemId)
  const toIds = to.itemIds.includes(itemId) ? to.itemIds : [...to.itemIds, itemId]

  const next: Circuit[] = []
  for (const c of circuits) {
    if (c.id === from.id) {
      if (fromIds.length > 0) {
        next.push(recomputeCircuit({ ...c, itemIds: fromIds }, itemPower, opts))
      }
      // from 为空 → 删除
    } else if (c.id === to.id) {
      next.push(recomputeCircuit({ ...c, itemIds: toIds }, itemPower, opts))
    } else {
      next.push({ ...c })
    }
  }
  return next
}

/** 重命名回路（纯函数）。 */
export function renameCircuit(circuits: Circuit[], circuitId: string, name: string): Circuit[] {
  return circuits.map((c) => (c.id === circuitId || c.code === circuitId ? { ...c, name } : { ...c }))
}

/** 更新断路器额定电流（6–63 A 整数），并重算容量/负载/使用率。 */
export function updateCircuitBreaker(
  circuits: Circuit[],
  circuitId: string,
  breakerA: number,
  itemPower: Record<string, number>,
  options?: CircuitPlanOptions
): Circuit[] {
  if (!Number.isInteger(breakerA) || breakerA < 6 || breakerA > 63) {
    throw new Error('断路器额定电流需为 6–63 A 整数')
  }
  const opts = resolveOptions(options)
  return circuits.map((c) => {
    if (c.id !== circuitId && c.code !== circuitId) return { ...c }
    return recomputeCircuit({ ...c, breakerA }, itemPower, opts)
  })
}

/** 按 itemPower 全量重算所有回路。 */
export function recomputeAll(
  circuits: Circuit[],
  itemPower: Record<string, number>,
  options?: CircuitPlanOptions
): Circuit[] {
  const opts = resolveOptions(options)
  return circuits.map((c) => recomputeCircuit(c, itemPower, opts))
}
