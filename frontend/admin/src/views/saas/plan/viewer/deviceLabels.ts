/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 设备显示名
 *
 * <p>为什么需要它：点位上的 {@code productName} 可能为空 ——
 * 「先画点位、后配产品」是正常流程（客户现场先定位，回办公室再选型），
 * 样本数据、模板生成的点位也常常只有类型没有产品。
 *
 * <p>直接显示「未命名设备」或空白，客户看不出这个点是灯还是窗帘。
 * 退到<b>设备域</b>（灯 / 窗帘 / 空调）比退到点位类型更准：
 * 点位类型只有「灯 / 开关 / 插座 / 传感器 / 窗帘 / 空调 / 面板」七类，
 * 而设备域是 HA 的真实语义，客户一眼能懂。
 */
import type { DesignerItem } from '@/api/saas/plan/designer'

const DOMAIN_LABEL: Record<string, string> = {
  light: '灯',
  cover: '窗帘',
  climate: '空调',
  switch: '开关',
  fan: '风扇',
  sensor: '传感器',
  binary_sensor: '传感器',
  media_player: '影音',
  lock: '门锁',
  vacuum: '扫地机',
  humidifier: '加湿器',
  water_heater: '热水器',
  camera: '摄像头'
}

export const domainLabel = (domain?: string | null): string =>
  (domain && DOMAIN_LABEL[domain]) || ''

/**
 * 点位的显示名
 *
 * 优先级：产品名 → 设备域 → 空串（由调用方决定要不要画通用图标）
 * 最后一个兜底不写「设备」两个字：卡片标题上写「设备」等于什么也没说，
 * 不如让调用方显示类型图标，图标本身就是信息。
 */
export const itemDisplayName = (item?: Partial<DesignerItem> | null): string =>
  item?.productName || domainLabel(item?.deviceVisual?.domain) || ''
