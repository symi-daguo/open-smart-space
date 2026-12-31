/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface ModuleVO {
  code: string
  name: string
  path: string
  enabled: boolean
  sort: number
  core: boolean
  defaultEnabled: boolean
  description: string
  dependsOn: string[]
  blockedBy: string[]
}

/** 板块清单（含当前租户开关） */
export const getModuleList = () => request.get<ModuleVO[]>({ url: '/saas/module/list' })

/** 修改板块开关 / 排序 */
export const updateModule = (data: { code: string; enabled: boolean; sort?: number }) =>
  request.put({ url: '/saas/module/update', data })

/** 恢复默认开关 */
export const resetModules = () => request.post({ url: '/saas/module/reset' })
// ==================== 板块联动规则 ====================

export interface LinkageRuleVO {
  code: string
  name: string
  description: string
  triggerDesc: string
  enabled: boolean
  /** 自动建单使用的售后类型编号（雪花 id，字符串透传，禁止 Number 转换） */
  typeId?: string | number
  typeName?: string
  triggerCount: number
  lastTriggerTime?: string
  lastTriggerResult?: string
  lastTriggerRef?: string
  dependsOnNames: string[]
  disabledDependNames: string[]
}

/** 联动规则清单（未配置过的规则也会返回，enabled=false） */
export const getLinkageRuleList = () => request.get<LinkageRuleVO[]>({ url: '/saas/module/linkage/list' })

/** 修改联动规则开关 / 自动建单售后类型 */
export const updateLinkageRule = (data: { code: string; enabled: boolean; typeId?: string | number }) =>
  request.put({ url: '/saas/module/linkage/update', data })
