/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface HallConfigVO {
  id?: number
  instanceId?: number
  /** 电视实体，如 media_player.shou_ting_dian_shi（HA androidtv 集成生成） */
  tvEntityId?: string
  /** 播报设备实体：智能音箱或支持 TTS 的电视 */
  ttsEntityId?: string
  /** 语音助手集成填对应域，HA 通用 TTS 填 tts */
  ttsDomain?: string
  /** 语音助手集成填对应服务名，HA 通用 TTS 填 speak */
  ttsService?: string
  /** 文本参数名：语音助手集成 text，HA 通用 message */
  ttsParam?: string
  /** 演示页地址模板，{planId} 占位 */
  castUrl?: string
  enabled?: number
  remark?: string
}

export interface HallCastResult {
  tvOk: boolean
  tvUrl?: string
  tvMessage?: string
  ttsOk: boolean
  ttsMessage?: string
  totalMs: number
}

export const getHallConfig = async () => {
  return await request.get({ url: '/saas/iot/hall/config' })
}

export const saveHallConfig = async (data: HallConfigVO) => {
  return await request.post({ url: '/saas/iot/hall/config', data })
}

/** 让电视打开方案演示页并播讲解词 */
export const castToHall = async (data: { planId: string | number; ttsText?: string; instanceId?: number }) => {
  return await request.post<HallCastResult>({ url: '/saas/iot/hall/cast', data })
}
