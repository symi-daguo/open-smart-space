/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 设备域兼容判断（前端侧，与后端 ProductDomainResolver 同口径）
 *
 * 用途：设计器绑定设备时，把「这个实体能不能用在当前点位上」标出来。
 *
 * 为什么前端也要一份：后端那份用于生成册子和兜底，但绑定时是即时交互 ——
 * 每敲一个字就发一次请求问后端「兼容吗」不现实。两份规则都不长，
 * 且都是「域 → 域」的静态比较，不会出现一边改另一边忘的情况
 * （真改了要两边一起改，这里留注释提醒）。
 *
 * 域取值直接用 HA 的 domain 名，前端不需要再维护翻译表。
 */

/** 精确匹配：产品域与实体域相同 */
export const COMPAT_EXACT = 2
/** 可接受：能绑，但能力会降级（如灯绑到 switch 上就没有调光滑杆） */
export const COMPAT_ACCEPTABLE = 1
/** 不兼容：大概率选错了 */
export const COMPAT_NONE = 0

const norm = (d?: string | null) => (d || '').trim().toLowerCase() || null

/**
 * 判断兼容等级
 *
 * 不硬拦：HA 的建模方式千差万别，硬拦会让用户明明有对应实体却绑不上。
 * 「可接受」只提示能力降级，「不兼容」也允许绑但明确标注。
 */
export const compatibility = (productDomain?: string | null, entityDomain?: string | null): number => {
  const p = norm(productDomain)
  const e = norm(entityDomain)
  if (!p || !e) {
    // 域不明就不下判断，当可接受 —— 拦了反而绑不上
    return COMPAT_ACCEPTABLE
  }
  if (p === e) {
    return COMPAT_EXACT
  }
  // 灯 / 风扇 / 影音常被简化成 switch：能开关，但失去调光、调速、音量
  if (['light', 'fan', 'media_player'].includes(p) && e === 'switch') {
    return COMPAT_ACCEPTABLE
  }
  // 窗帘有时是开关继电器驱动，没有位置反馈
  if (p === 'cover' && e === 'switch') {
    return COMPAT_ACCEPTABLE
  }
  // 空调在部分网关下只暴露成 switch（只能开关，不能调温）
  if (p === 'climate' && e === 'switch') {
    return COMPAT_ACCEPTABLE
  }
  // 温湿度、门磁、人体在 HA 里常同时有 sensor 与 binary_sensor
  if (
    (p === 'sensor' && e === 'binary_sensor') ||
    (p === 'binary_sensor' && e === 'sensor')
  ) {
    return COMPAT_ACCEPTABLE
  }
  return COMPAT_NONE
}

/**
 * 兼容提示文案
 *
 * 空串表示「不用提示」（精确匹配）。文案要说清后果，不是「不推荐」这种空话 ——
 * 用户要知道绑上去之后少的是什么能力。
 */
export const compatibilityHint = (productDomain?: string | null, entityDomain?: string | null): string => {
  const level = compatibility(productDomain, entityDomain)
  if (level === COMPAT_EXACT) {
    return ''
  }
  const p = norm(productDomain)
  const e = norm(entityDomain)
  if (level === COMPAT_NONE) {
    return `该实体是「${e}」，与这个点位要的「${p}」不是同一类，多半选错了`
  }
  if (e === 'switch') {
    return `该实体是「switch」，只能开关 —— 调光/开合/调温这些参数会没有`
  }
  if (p === 'sensor' || p === 'binary_sensor') {
    return `传感器类实体只能读数值，不能下发控制`
  }
  return `该实体是「${e}」，能力可能不完全对应`
}
