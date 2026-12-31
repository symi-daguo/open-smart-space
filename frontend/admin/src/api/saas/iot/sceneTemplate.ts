/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 场景模板（配方库）
 *
 * 和场景的关系：模板是行业标配的 10 套动作，应用后生成一条本租户的 iot_scene（草稿）。
 * 模板里不写具体实体名，只写「哪个房间的什么设备」，应用时按项目设备清单解析。
 */

/** 模板里的一条动作（room 是选择器，不是真实实体） */
export interface SceneTemplateAction {
  domain: string
  service: string
  /** "*" = 全屋该类设备；"客厅" = 该房间第一台 */
  room?: string
  delayMs?: number
  data?: Record<string, any>
}

export interface SceneTemplateVO {
  id: number
  code: string
  name: string
  category: string
  description?: string
  iconKey?: string
  sort?: number
  /** 平台预置（tenant_id=0）：只读，可复制成本租户场景 */
  official?: boolean
  actions?: SceneTemplateAction[]
}

/** 预演结果：每条动作能匹配到哪台设备 */
export interface SceneTemplatePreviewVO {
  template: string
  matched: {
    delayMs?: number
    domain: string
    service: string
    entityId: string
    name: string
  }[]
  /** 匹配不上的动作说明，如「客厅没有可用的窗帘电机」 */
  missing: string[]
  summary: {
    deviceCount: number
    actionCount: number
    missingCount: number
  }
}

export const getSceneTemplateList = async (): Promise<SceneTemplateVO[]> => {
  return await request.get({ url: '/saas/iot/scene-template/list' })
}

/**
 * 预演：该模板应用到该项目能匹配到几台设备
 *
 * 存在的意义是「先看再点」：不然用户点完应用才发现一半动作找不到设备。
 */
export const previewSceneTemplate = async (templateId: string | number, projectId: string | number) => {
  return await request.get({
    url: '/saas/iot/scene-template/preview',
    params: { templateId, projectId }
  })
}

/** 应用模板，返回生成的场景编号（草稿态） */
export const applySceneTemplate = async (templateId: string | number, projectId: string | number) => {
  return await request.post({
    url: '/saas/iot/scene-template/apply',
    data: { templateId, projectId }
  })
}
