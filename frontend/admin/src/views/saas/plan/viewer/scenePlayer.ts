/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 场景「预演」：把 HA 服务调用换算成画布上的设备视觉状态
 *
 * <p><b>这里只改前端对象，绝不真的下发设备</b>。
 * 用途是两种：
 *   ① 客户在分享页点「回家模式」——必须看得见灯一盏盏亮起来，但不能真开业主家的灯；
 *   ② 设计师在演示视图试场景——先看效果，确认了再去真机调试。
 *
 * <p>为什么不直接调后端 dispatch 再刷新：
 * 那样每播一个场景就要等一整个往返，四五个动作串起来至少 2 秒才动第一盏灯，
 * 客户体验像卡死。这里按 delayMs 本地排程，动作立刻可见；
 * 真下发是另一件事（需要确认与权限），不在这个文件里。
 */
import type { DeviceVisual } from '@/api/saas/plan/designer'

/** 场景动作（与后端 PlanSharePublicRespVO.ActionVO 同构） */
export interface SceneAction {
  entityId: string
  domain?: string
  service?: string
  data?: Record<string, any>
  delayMs?: number
}

const num = (v: any): number | null => {
  if (v === null || v === undefined || v === '') {
    return null
  }
  const n = Number(v)
  return Number.isFinite(n) ? n : null
}

/** HA 的 brightness 是 0~255，画布用的是百分比 */
const toPct = (raw: any): number | null => {
  const v = num(raw)
  if (v === null) {
    return null
  }
  return Math.max(0, Math.min(100, Math.round((v / 255) * 100)))
}

/** rgb_color 是 [r,g,b] 数组 */
const toHex = (raw: any): string | null => {
  if (!Array.isArray(raw) || raw.length < 3) {
    return null
  }
  const hex = raw
    .slice(0, 3)
    .map((x) => Math.max(0, Math.min(255, Number(x) || 0)).toString(16).padStart(2, '0'))
    .join('')
  return '#' + hex
}

const toBool = (raw: any): boolean | null => {
  if (raw === null || raw === undefined) {
    return null
  }
  if (typeof raw === 'boolean') {
    return raw
  }
  const text = String(raw).toLowerCase()
  return text === 'true' || text === 'on' || text === '1'
}

/**
 * 一条动作应用到视觉状态上
 *
 * <p>返回新对象而不是原地改：画布上点位是 props 传下来的，
 * 原地改会让「原始状态」也被污染，重播时就回不到起点。
 *
 * <p>认不出的 service 一律原样返回。宁可这条动作看起来没生效，
 * 也不要凭猜测把状态改错 —— 客户看到灯自己灭了会更困惑。
 */
const applyRawVisual = (visual: DeviceVisual, action: SceneAction): DeviceVisual => {
  const service = (action.service || '').toLowerCase()
  const data = action.data || {}
  const domain = visual.domain || action.domain || ''
  const next: DeviceVisual = { ...visual }

  if (domain === 'light') {
    if (service === 'turn_on') {
      next.on = true
      // 不带亮度就是「按上次亮度开」，这里保持原值，不擅自拉满
      const pct = toPct(data.brightness_pct ?? data.brightness)
      if (pct !== null) {
        next.brightnessPct = pct
      }
      const kelvin = num(data.color_temp_kelvin ?? data.kelvin)
      if (kelvin !== null) {
        next.colorTempK = kelvin
      }
      const hex = toHex(data.rgb_color)
      if (hex) {
        next.rgbHex = hex
      }
      return next
    }
    if (service === 'turn_off') {
      next.on = false
      return next
    }
    if (service === 'toggle') {
      next.on = !visual.on
      return next
    }
    return next
  }

  if (domain === 'cover') {
    if (service === 'open_cover') {
      next.on = true
      next.positionPct = 100
      return next
    }
    if (service === 'close_cover') {
      next.on = false
      next.positionPct = 0
      return next
    }
    if (service === 'set_cover_position') {
      const pct = num(data.position)
      if (pct !== null) {
        next.positionPct = Math.max(0, Math.min(100, Math.round(pct)))
        next.on = next.positionPct > 0
      }
      return next
    }
    if (service === 'stop_cover') {
      return next
    }
    return next
  }

  if (domain === 'climate') {
    if (service === 'turn_on') {
      next.on = true
      return next
    }
    if (service === 'turn_off') {
      next.on = false
      return next
    }
    const temp = num(data.temperature)
    if (temp !== null) {
      next.targetTemp = temp
    }
    if (data.hvac_mode) {
      next.hvacMode = String(data.hvac_mode)
      next.on = String(data.hvac_mode).toLowerCase() !== 'off'
    }
    if (data.fan_mode) {
      next.fanSpeed = String(data.fan_mode)
    }
    return next
  }

  // switch / fan / media_player / 其它：只认开关
  const on = toBool(data.on)
  if (service === 'turn_on' || service === 'open_cover') {
    next.on = true
  } else if (service === 'turn_off' || service === 'close_cover') {
    next.on = false
  } else if (service === 'toggle') {
    next.on = !visual.on
  } else if (on !== null) {
    next.on = on
  }
  return next
}

/**
 * 排程播放一个场景
 *
 * @param actions  已按 delayMs 升序的动作
 * @param resolve  把 entityId 换成画布上的点位 key（返回 null 表示这个点不在画布上）
 * @param apply    应用到某个点位
 * @param onStep   每执行一条回调（界面用来高亮「正在发生」）
 * @param speed    倍速；<1 更慢，方便讲解
 * @returns 取消函数 —— 离开页面 / 重播时必须调，否则旧排程会继续改新状态
 */
/**
 * 状态文案重算
 *
 * <p><b>为什么必须做</b>：`applyRawVisual` 只改 `on` / `brightnessPct` 这类结构化字段，
 * 从不碰 `stateText` —— 而卡片上的「状态」显示的是 `stateText`。
 * 结果就是点完场景后：开关是蓝色（on=true）、状态却写着「关」（还是播放前的旧文案），
 * 客户看着自相矛盾。
 *
 * <p>文案格式对齐后端 `DeviceVisualResolver`：
 * 灯 `开 · 80%`、窗帘 `全开` / `开 60%`、其他 `开` / `关`。
 * 空调的 `制冷 · 26℃` 依赖模式翻译，这里不重算，保持后端给的原值。
 */
const withStateText = (v: DeviceVisual): DeviceVisual => {
  if (v.domain === 'light') {
    v.stateText = v.on ? `开 · ${v.brightnessPct ?? 100}%` : '关'
  } else if (v.domain === 'cover') {
    const pos = v.positionPct ?? 0
    v.stateText = pos <= 0 ? '关' : pos >= 100 ? '全开' : `开 ${pos}%`
  } else if (v.domain === 'climate') {
    // 保留后端文案：模式名（制冷/制热）的翻译在前端没有一份权威映射，别自己编
  } else if (v.domain) {
    v.stateText = v.on ? '开' : '关'
  }
  return v
}

/** 场景动作 → 视觉状态（含状态文案） */
export const applyActionToVisual = (visual: DeviceVisual, action: SceneAction): DeviceVisual => {
  return withStateText(applyRawVisual(visual, action))
}

/**
 * 本地控制一个点位：只改 visual，**不发请求**（演示页 / 只读分享页共用）
 *
 * <p>只读分享（allowDevice=false）绝不能下发 —— 否则公开控制接口返回
 * SHARE_DEVICE_DISABLED，客户看到报错、画面零变化。stateText 按后端格式重算，
 * climate / sensor 保留后端文案（温度有设备侧取整，本地猜不准）。
 */
export const applyLocalControl = (
  item: any,
  payload?: { service: string; data?: Record<string, any> }
): DeviceVisual | null => {
  if (!item?.deviceVisual || !payload?.service) return null
  const next = applyActionToVisual(item.deviceVisual, {
    entityId: '',
    domain: item.deviceVisual.domain || item.deviceDomain || '',
    service: payload.service,
    delayMs: 0,
    data: payload.data || {}
  })
  const dom = next.domain || ''
  if (dom === 'light') {
    const pct = next.on && next.brightnessPct != null ? ` · ${Math.round(next.brightnessPct)}%` : ''
    next.stateText = next.on ? `开${pct}` : '关'
  } else if (dom === 'cover') {
    const pct = next.positionPct ?? (next.on ? 100 : 0)
    next.stateText = pct <= 0 ? '关 · 0%' : `开 · ${Math.round(pct)}%`
  } else if (dom === 'switch' || dom === 'fan') {
    next.stateText = next.on ? '开' : '关'
  }
  item.deviceVisual = next
  return next
}

export const playScene = (
  actions: SceneAction[],
  resolve: (entityId: string) => string | null,
  apply: (itemKey: string, action: SceneAction) => void,
  onStep?: (entityId: string, index: number) => void,
  speed = 1
): (() => void) => {
  const timers: number[] = []
  actions.forEach((action, index) => {
    const key = resolve(action.entityId)
    if (!key) {
      return
    }
    const delay = Math.max(0, Number(action.delayMs) || 0) / Math.max(0.2, speed)
    timers.push(
      window.setTimeout(() => {
        apply(key, action)
        onStep?.(action.entityId, index)
      }, delay)
    )
  })
  return () => timers.forEach((t) => window.clearTimeout(t))
}

/**
 * 一次算出场景的**终态**（不排程、不等时间）
 *
 * <p>为什么需要它：逐条 setTimeout 排程在实测里不可靠 —— 同一个「睡眠模式」
 * （24 条动作、15 条 0ms 的 turn_off）点下去，画布上 21 盏灯只灭了 1 盏；
 * 而结构几乎相同的「全屋关闭」（22 条）能全灭。排程这一层查不出原因，
 * 但客户要的是「点完画面就等于这个场景」。
 *
 * <p>所以点击时先同步算一遍终态直接落上去，动画交给 CSS transition；
 * 排程只负责进度条的观感。两者结果一致，重复执行幂等。
 */
export const buildSceneOverrides = (
  actions: SceneAction[],
  entityItemMap: Record<string, any>,
  itemMap: Map<string, any>
): Record<string, DeviceVisual> => {
  const state: Record<string, DeviceVisual> = {}
  for (const action of actions) {
    const raw = action.entityId ? entityItemMap[action.entityId] : null
    if (raw === null || raw === undefined) {
      continue
    }
    const key = String(raw)
    const base = state[key] || itemMap.get(key)?.deviceVisual
    if (!base) {
      continue
    }
    state[key] = applyActionToVisual({ ...base }, action)
  }
  return state
}
