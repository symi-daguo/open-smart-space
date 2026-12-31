/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 离线注册点位图标集（Material Design Icons 裁剪版）
 *
 * 为什么必须有这一步：
 *   `@iconify/vue` 的 <Icon> 在拿不到本地图标数据时会**去 api.iconify.design 拉**。
 *   本项目是内网/客户现场部署，那边连不上外网 —— 结果是图标全部渲染成空白，
 *   不报错、不告警，只在客户面前「图标没了」。
 *
 * 为什么不全量注册 mdi：
 *   完整集合 7000+ 图标 / 3.3MB。点位图标库实际只用到 135 个，
 *   用 scripts/gen-iconify-subset.mjs 裁到 41KB 打进包，离线且不拖慢首屏。
 *
 * 幂等：addCollection 重复调用会覆盖，这里用模块级标记防重复。
 */
import { addCollection } from '@iconify/vue'
import mdiSubset from '@/assets/iconify/mdi-subset.json'

let registered = false

/** 注册点位图标集（可重复调用，只有第一次真干活） */
export const ensurePlanIcons = (): void => {
  if (registered) {
    return
  }
  addCollection(mdiSubset as any)
  registered = true
}
