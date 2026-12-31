/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 回路规划内核单测（规格 B4 / B4 样例⑥）
 * 默认：220V、降额 0.8；照明 10A=1760W / 插座 16A=2816W / 空调 20A=3520W；
 * 点数上限 照明 16 / 插座 8 / 空调 1。
 */

import { describe, expect, it } from 'vitest'
import {
  computeCircuits,
  capacityWFor,
  splitCircuit,
  mergeCircuits,
  moveCircuitItem,
  updateCircuitBreaker,
  classifyCircuitType
} from './circuits'
import type { Circuit, CircuitItemInput } from './types'

function item(id: string, over: Partial<CircuitItemInput> = {}): CircuitItemInput {
  return { id, roomId: 'r1', roomName: '客厅', ...over }
}

function rawCircuit(
  id: string,
  type: Circuit['type'],
  itemIds: string[],
  powerMap: Record<string, number>
): Circuit {
  const breakerA = type === 'lighting' ? 10 : type === 'socket' ? 16 : 20
  const capacity = capacityWFor(breakerA, 220, 0.8)
  const load = itemIds.reduce((a, id) => a + powerMap[id], 0)
  return {
    id,
    code: id.split('-')[1],
    name: `客厅-${type}回路`,
    type,
    typeName: type === 'lighting' ? '照明' : type === 'socket' ? '插座' : '空调',
    breakerA,
    maxPoints: type === 'lighting' ? 16 : type === 'socket' ? 8 : 1,
    roomIds: ['r1'],
    roomNames: ['客厅'],
    itemIds,
    loadW: Math.round(load * 10) / 10,
    capacityW: Math.round(capacity * 10) / 10,
    usagePct: Math.round((load / capacity) * 1000) / 10,
    overloaded: load > capacity,
    issues: []
  }
}

describe('容量与降额', () => {
  it('80% 降额容量：照明 1760 / 插座 2816 / 空调 3520 W', () => {
    expect(capacityWFor(10)).toBe(1760)
    expect(capacityWFor(16)).toBe(2816)
    expect(capacityWFor(20)).toBe(3520)
  })

  it('类型判定：1 照明 / 3 插座 / 6 空调 / 9 AP 不属负载', () => {
    expect(classifyCircuitType(item('x', { pointType: 1 }))).toBe('lighting')
    expect(classifyCircuitType(item('x', { pointType: 3 }))).toBe('socket')
    expect(classifyCircuitType(item('x', { pointType: 6 }))).toBe('ac')
    expect(classifyCircuitType(item('x', { pointType: 9 }))).toBeNull()
  })
})

describe('自动装箱', () => {
  it('100 盏 × 20W 照明：16 点上限 → 7 路（16×6 + 4），总负载 2000W', () => {
    const items = Array.from({ length: 100 }, (_, i) =>
      item(`l${i}`, { pointType: 1, powerW: 20 })
    )
    const result = computeCircuits(items)
    expect(result.circuits.length).toBe(7)
    expect(result.circuits.map((c) => c.itemIds.length)).toEqual([16, 16, 16, 16, 16, 16, 4])
    expect(result.summary.lightingLoadW).toBe(2000)
    expect(result.summary.overloadedCount).toBe(0)
  })

  it('单点超载：4000W 空调 > 3520W 容量，独占一路并标记单点超载', () => {
    const result = computeCircuits([item('ac1', { pointType: 6, powerW: 4000 })])
    expect(result.circuits.length).toBe(1)
    expect(result.circuits[0].overloaded).toBe(true)
    expect(result.circuits[0].issues.some((s) => s.includes('单点'))).toBe(true)
  })

  it('类型与房间隔离：同房间照明 / 插座 / 空调分属三类回路', () => {
    const result = computeCircuits([
      item('l1', { pointType: 1, powerW: 12 }),
      item('s1', { pointType: 3, powerW: 100 }),
      item('a1', { pointType: 6, powerW: 1500 })
    ])
    expect(result.circuits.map((c) => c.type)).toEqual(['lighting', 'socket', 'ac'])
  })

  it('非负载设备（开关/传感器/面板/AP/其他）进入 skipped，不占回路', () => {
    const result = computeCircuits([
      item('sw1', { pointType: 2 }),
      item('se1', { pointType: 4 }),
      item('pa1', { pointType: 7 }),
      item('ap1', { pointType: 9 }),
      item('ot1', { pointType: 8 })
    ])
    expect(result.circuits.length).toBe(0)
    expect(result.skipped.length).toBe(5)
    expect(result.skipped.every((s) => s.reason.includes('非负载'))).toBe(true)
  })
})

describe('编辑纯函数', () => {
  it('拆分：5 点 → 3 留原回路、2 进新回路，id 确定性 -s1', () => {
    const power = { i1: 12, i2: 12, i3: 12, i4: 12, i5: 12 }
    const c = rawCircuit('lighting-L1', 'lighting', ['i1', 'i2', 'i3', 'i4', 'i5'], power)
    const next = splitCircuit([c], c.id, power)
    expect(next.length).toBe(2)
    expect(next[0].itemIds).toEqual(['i1', 'i2', 'i3'])
    expect(next[1].itemIds).toEqual(['i4', 'i5'])
    expect(next[1].id).toBe('lighting-L1-s1')
    expect(next[1].name).toContain('拆分1')
  })

  it('单点回路不允许拆分，返回原样', () => {
    const power = { i1: 12 }
    const c = rawCircuit('lighting-L1', 'lighting', ['i1'], power)
    const next = splitCircuit([c], c.id, power)
    expect(next.length).toBe(1)
  })

  it('合并同类型：点位/房间去重并入 target', () => {
    const power = { i1: 12, i2: 12, i3: 12, i4: 12 }
    const c1 = rawCircuit('lighting-L1', 'lighting', ['i1', 'i2'], power)
    const c2 = rawCircuit('lighting-L2', 'lighting', ['i3', 'i4'], power)
    const merged = mergeCircuits([c1, c2], c1.id, c2.id, power)
    expect(merged.length).toBe(1)
    expect(merged[0].itemIds).toEqual(['i1', 'i2', 'i3', 'i4'])
  })

  it('合并同类型超载：2000W > 1760W 标记超载', () => {
    const power = { i1: 500, i2: 500, i3: 500, i4: 500 }
    const c1 = rawCircuit('lighting-L1', 'lighting', ['i1', 'i2'], power)
    const c2 = rawCircuit('lighting-L2', 'lighting', ['i3', 'i4'], power)
    const merged = mergeCircuits([c1, c2], c1.id, c2.id, power)
    expect(merged[0].overloaded).toBe(true)
    expect(merged[0].issues.some((s) => s.includes('超过容量'))).toBe(true)
  })

  it('合并不同类型抛错：仅同类型回路可合并', () => {
    const power = { i1: 12, i2: 100 }
    const c1 = rawCircuit('lighting-L1', 'lighting', ['i1'], power)
    const c2 = rawCircuit('socket-S1', 'socket', ['i2'], power)
    expect(() => mergeCircuits([c1, c2], c1.id, c2.id, power)).toThrow('仅同类型回路可合并')
  })

  it('移动点位：同类型从 from 移到 to，from 为空则删除', () => {
    const power = { i1: 12, i2: 12 }
    const c1 = rawCircuit('lighting-L1', 'lighting', ['i1', 'i2'], power)
    const c2 = rawCircuit('lighting-L2', 'lighting', [], power)
    const next = moveCircuitItem([c1, c2], 'i2', c1.id, c2.id, power)
    expect(next.find((c) => c.id === c1.id)?.itemIds).toEqual(['i1'])
    expect(next.find((c) => c.id === c2.id)?.itemIds).toEqual(['i2'])
  })

  it('跨类型移动抛错：仅同类型回路可移动点位', () => {
    const power = { i1: 12, i2: 100 }
    const c1 = rawCircuit('lighting-L1', 'lighting', ['i1'], power)
    const c2 = rawCircuit('socket-S1', 'socket', ['i2'], power)
    expect(() => moveCircuitItem([c1, c2], 'i2', c2.id, c1.id, power)).toThrow('仅同类型回路可移动点位')
  })

  it('更新断路器：16A 容量 2816W；5A 越界抛错', () => {
    const power = { i1: 12 }
    const c = rawCircuit('lighting-L1', 'lighting', ['i1'], power)
    const next = updateCircuitBreaker([c], c.id, 16, power)
    expect(next[0].capacityW).toBe(2816)
    expect(() => updateCircuitBreaker([c], c.id, 5, power)).toThrow('6–63 A')
  })
})
