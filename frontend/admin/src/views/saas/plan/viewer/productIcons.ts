/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 客户侧「产品名 → 点位图标」离线兜底
 *
 * 为什么需要：
 *   1. 客户分享页免登录，`usePointIconMap` 明确跳过加载图标库（防 401 弹窗），
 *      所以管理端上传的自定义图标只能靠后端下发 `iconUrl`；
 *   2. 存量方案的 `plan_item.icon_key` 多为 null、产品也可能没绑 `point_icon_id`，
 *      这时客户页会退化成一个 9px 彩色圆点 —— 客户根本看不出这里装的是什么。
 *
 * 优先级（由 ViewerStage#iconRefOf 统一裁决）：
 *   item.iconUrl（管理端可更新，实时下发） > item.iconKey（iconify）
 *   > 本文件按产品名匹配 > 按 pointType 给通用图标 > 彩色圆点
 *
 * ★ 只用 `@/assets/iconify/mdi-subset.json` 里**确实注册过**的图标名。
 *   `<Icon>` 拿不到本地数据会去 api.iconify.design 拉，内网部署下就是空白且不报错
 *   （见 designer/iconifyOffline.ts 的注释）。新增映射前先核对子集，别凭印象写。
 */
/** 关键词 → mdi 图标名。长词优先，顺序无所谓（匹配时按关键词长度排序） */
const KEYWORD_ICONS: ReadonlyArray<[string, string]> = [
  // 灯光
  ['磁吸轨道灯', 'track-light'],
  ['轨道灯', 'track-light'],
  ['吸顶灯', 'ceiling-light'],
  ['嵌入式射灯', 'light-recessed'],
  ['筒灯', 'light-recessed'],
  ['射灯', 'lightbulb-spot'],
  ['灯带', 'led-strip-variant'],
  ['线形灯', 'led-strip-variant'],
  ['壁灯', 'wall-sconce'],
  ['吊灯', 'chandelier'],
  ['落地灯', 'floor-lamp'],
  ['台灯', 'desk-lamp'],
  ['调光模块', 'brightness-6'],
  ['调光', 'brightness-6'],
  ['灯', 'lightbulb'],
  // 窗帘
  ['窗帘轨道', 'curtains'],
  ['电动窗帘', 'curtains'],
  ['窗帘', 'curtains'],
  ['窗纱', 'blinds'],
  ['百叶', 'blinds-horizontal'],
  ['卷帘', 'roller-shade'],
  // 暖通
  ['中央空调', 'air-conditioner'],
  ['空调', 'air-conditioner'],
  ['温控器', 'thermometer'],
  ['新风', 'air-filter'],
  ['地暖', 'heat-wave'],
  ['风扇', 'ceiling-fan'],
  ['净化器', 'air-purifier'],
  // 开关 / 面板 / 插座
  ['智能开关', 'light-switch'],
  ['开关面板', 'light-switch'],
  ['开关', 'toggle-switch'],
  ['场景面板', 'view-dashboard'],
  ['面板', 'button-pointer'],
  ['插座', 'power-socket-us'],
  ['USB', 'usb-port'],
  // 传感器 / 安防
  ['人体存在', 'motion-sensor'],
  ['人体感应', 'motion-sensor'],
  ['传感器', 'radar'],
  ['门磁', 'door-closed'],
  ['烟感', 'smoke-detector'],
  ['水浸', 'leak'],
  ['燃气', 'gas-cylinder'],
  ['摄像头', 'cctv'],
  // 影音 / 网关
  ['音箱', 'speaker'],
  ['音响', 'speaker'],
  ['网关', 'access-point-network'],
  ['主机', 'home-automation']
]

/** pointType → 通用图标（1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他） */
const TYPE_ICONS: Record<number, string> = {
  1: 'lightbulb',
  2: 'light-switch',
  3: 'power-socket-us',
  4: 'radar',
  5: 'curtains',
  6: 'air-conditioner',
  7: 'button-pointer',
  8: 'home-automation'
}

/**
 * 按产品名匹配图标，返回带 `mdi:` 前缀的 iconify 名。
 * 匹配不到时按 pointType 给通用图标；pointType 也没有就返回 null（调用方画彩点）。
 */
export const matchProductIcon = (productName?: string | null, pointType?: number | null): string | null => {
  const name = (productName || '').trim()
  if (name) {
    let best: { icon: string; len: number } | null = null
    for (const [word, icon] of KEYWORD_ICONS) {
      if (name.includes(word) && (!best || word.length > best.len)) {
        best = { icon, len: word.length }
      }
    }
    if (best) {
      return `mdi:${best.icon}`
    }
  }
  const fallback = pointType == null ? undefined : TYPE_ICONS[pointType]
  return fallback ? `mdi:${fallback}` : null
}
