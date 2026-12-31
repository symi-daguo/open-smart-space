/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 适配器单测（规格 B5）
 * 优先级：params（有效数字 >0）> lightingDefaults（产品默认）> FALLBACK_LAMP。
 */

import { describe, expect, it } from 'vitest'
import {
  FALLBACK_LAMP,
  classifyPointType,
  isLampItem,
  isApItem,
  resolveLampParams,
  resolveApParams,
  buildIlluminanceInput,
  buildWifiInput,
  buildCircuitItems
} from './adapters'
import type { DesignerItemLike } from './adapters'
import type { AnalysisRoom } from './types'

function item(over: Partial<DesignerItemLike> = {}): DesignerItemLike {
  return { id: 'p1', posX: 100, posY: 200, ...over }
}

const floorplan = { id: 'f1', scaleRatio: 100 }
const rooms: AnalysisRoom[] = [{ id: 'r1', name: '客厅', rectX: 0, rectY: 0, rectW: 500, rectH: 500 }]

describe('点位类型判定', () => {
  it('pointType 直接映射：灯 / 插座 / 空调 / AP', () => {
    expect(classifyPointType(item({ pointType: 1 }))).toBe('lighting')
    expect(classifyPointType(item({ pointType: 3 }))).toBe('socket')
    expect(classifyPointType(item({ pointType: 6 }))).toBe('ac')
    expect(classifyPointType(item({ pointType: 9 }))).toBe('ap')
  })

  it('deviceDomain 与名称关键词推断', () => {
    expect(classifyPointType(item({ deviceDomain: 'light' }))).toBe('lighting')
    expect(classifyPointType(item({ deviceDomain: 'climate' }))).toBe('ac')
    expect(classifyPointType(item({ productName: '壁挂空调' }))).toBe('ac')
    expect(classifyPointType(item({ productName: '五孔插座' }))).toBe('socket')
    expect(classifyPointType(item({ productName: '筒灯' }))).toBe('lighting')
    expect(classifyPointType(item({ productName: '双频路由器' }))).toBe('ap')
    expect(classifyPointType(item({ productName: '人体传感器' }))).toBe('other')
  })

  it('isLampItem / isApItem', () => {
    expect(isLampItem(item({ pointType: 1 }))).toBe(true)
    expect(isApItem(item({ pointType: 9 }))).toBe(true)
  })
})

describe('灯具参数优先级', () => {
  it('全缺省 → 兜底值，source=fallback', () => {
    const r = resolveLampParams(item())
    expect(r.fluxLm).toBe(FALLBACK_LAMP.fluxLm)
    expect(r.powerW).toBe(FALLBACK_LAMP.powerW)
    expect(r.beamAngleDeg).toBe(FALLBACK_LAMP.beamAngleDeg)
    expect(r.source).toBe('fallback')
  })

  it('产品默认带入：source=product', () => {
    const r = resolveLampParams(
      item({ lightingDefaults: { fluxLm: 1000, powerW: 18, beamAngleDeg: 110 } })
    )
    expect(r.fluxLm).toBe(1000)
    expect(r.powerW).toBe(18)
    expect(r.beamAngleDeg).toBe(110)
    expect(r.source).toBe('product')
  })

  it('点位 params 覆盖产品默认：source=params，缺省字段回退产品/兜底', () => {
    const r = resolveLampParams(
      item({
        lightingDefaults: { fluxLm: 1000, powerW: 18, beamAngleDeg: 110 },
        params: { fluxLm: 1500, powerW: 24 }
      })
    )
    expect(r.fluxLm).toBe(1500)
    expect(r.powerW).toBe(24)
    expect(r.beamAngleDeg).toBe(110) // 未覆盖 → 产品默认
    expect(r.source).toBe('params')
  })

  it('无效/非正数不覆盖，继续向下回退', () => {
    const r = resolveLampParams(
      item({
        lightingDefaults: { fluxLm: 1000, powerW: 18, beamAngleDeg: 110 },
        params: { fluxLm: NaN, powerW: 0 }
      })
    )
    expect(r.fluxLm).toBe(1000)
    expect(r.powerW).toBe(18)
    expect(r.source).toBe('product')
  })

  it('非灯具点位也返回兜底字段（内核不使用）', () => {
    const r = resolveLampParams(item({ pointType: 9 }))
    expect(r.isLamp).toBe(false)
    expect(r.fluxLm).toBe(FALLBACK_LAMP.fluxLm)
  })
})

describe('AP 参数解析', () => {
  it('默认 2.4G / 20 dBm / 自动信道 / 0 dBi', () => {
    const r = resolveApParams(item())
    expect(r.band).toBe('2.4')
    expect(r.txPowerDbm).toBe(20)
    expect(r.channel).toBeNull()
    expect(r.antennaGainDbi).toBe(0)
  })

  it('params 覆盖频段 / 功率 / 信道 / 增益', () => {
    const r = resolveApParams(
      item({ params: { band: '5', txPowerDbm: 23, channel: 36, antennaGainDbi: 3 } })
    )
    expect(r.band).toBe('5')
    expect(r.txPowerDbm).toBe(23)
    expect(r.channel).toBe(36)
    expect(r.antennaGainDbi).toBe(3)
  })
})

describe('内核输入构建', () => {
  it('照度输入：仅纳入已放置灯具，参数按优先级解析', () => {
    const inputs = [
      item({ id: 'l1', pointType: 1, params: { fluxLm: 1500, powerW: 24 } }),
      item({ id: 'ap1', pointType: 9 }),
      item({ id: 'unplaced', pointType: 1, posX: null, posY: null })
    ]
    const input = buildIlluminanceInput(floorplan, rooms, [], inputs)
    expect(input.lights.length).toBe(1)
    expect(input.lights[0].id).toBe('l1')
    expect(input.lights[0].fluxLm).toBe(1500)
    expect(input.lights[0].powerW).toBe(24)
  })

  it('WiFi 输入：仅纳入已放置 AP', () => {
    const inputs = [
      item({ id: 'ap1', pointType: 9, params: { band: '5', channel: 44 } }),
      item({ id: 'l1', pointType: 1 })
    ]
    const input = buildWifiInput(floorplan, rooms, [], inputs)
    expect(input.aps.length).toBe(1)
    expect(input.aps[0].band).toBe('5')
    expect(input.aps[0].channel).toBe(44)
  })

  it('回路输入：照明取灯具功率；插座/空调无功率交内核默认；房间名由 rooms 补全', () => {
    const inputs = [
      item({ id: 'l1', pointType: 1, params: { powerW: 18 }, roomId: 'r1' }),
      item({ id: 's1', pointType: 3, roomId: 'r1' }),
      item({ id: 'a1', pointType: 6, powerW: 1500, roomId: 'r1' }),
      item({ id: 'sw1', pointType: 2 })
    ]
    const circuits = buildCircuitItems(inputs, rooms)
    expect(circuits.length).toBe(3)
    const lamp = circuits.find((c) => c.id === 'l1')
    expect(lamp?.powerW).toBe(18)
    const socket = circuits.find((c) => c.id === 's1')
    expect(socket?.powerW).toBeNull()
    expect(circuits.every((c) => c.roomName === '客厅')).toBe(true)
  })
})
