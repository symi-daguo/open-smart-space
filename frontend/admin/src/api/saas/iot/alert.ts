/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 设备告警
 *
 * 后端在 0.1.2 就做完了（AlertController 7 个接口 + iot_alert_rule / iot_alert_event 两张表），
 * 但前端一直是空的：没有 api 文件、没有页面、saas:iot:alert:* 四个权限也没配菜单。
 * 结果只有超管能调（绕过 @PreAuthorize），普通角色一律 403，界面上也看不到入口。
 *
 * 这个文件对齐后端 AlertController 的真实签名，字段以 AlertRuleDO / AlertEventDO 为准。
 */

// ============ 常量 ============

/** 规则类型。type=3 才需要 operator + threshold */
export const ALERT_TYPE = {
  1: { label: '实例离线', desc: 'HA 实例心跳断了' },
  2: { label: '设备离线', desc: '某个设备不可用' },
  3: { label: '设备数值阈值', desc: '温度/湿度等超过阈值' }
}

/** 事件级别 */
export const ALERT_LEVEL = {
  1: { label: '提醒', type: 'info' as const },
  2: { label: '警告', type: 'warning' as const },
  3: { label: '严重', type: 'danger' as const }
}

/** 比较符，仅 type=3 用 */
export const ALERT_OPERATOR = {
  gt: { label: '大于' },
  gte: { label: '大于等于' },
  lt: { label: '小于' },
  lte: { label: '小于等于' },
  eq: { label: '等于' }
}

/** 通知状态 */
export const ALERT_NOTIFY_STATUS = {
  0: { label: '无需通知', type: 'info' as const },
  1: { label: '已发送', type: 'success' as const },
  2: { label: '未配置', type: 'warning' as const },
  3: { label: '发送失败', type: 'danger' as const }
}

/** 通知渠道 */
export const ALERT_NOTIFY_CHANNEL = {
  1: { label: '群机器人 Webhook' }
}

// ============ 规则 ============

export interface AlertRuleVO {
  id?: number
  name: string
  type: number
  /** type=1 为实例编号，type=2/3 为设备编号；空表示全部 */
  targetId?: number
  operator?: string
  threshold?: number
  level: number
  enabled: boolean
  notifyChannel: number
  remark?: string
}

export const getAlertRulePage = async (params: any) => {
  return await request.get({ url: '/saas/iot/alert/rule/page', params })
}

export const getAlertRule = async (id: number) => {
  return await request.get({ url: '/saas/iot/alert/rule/get?id=' + id })
}

export const createAlertRule = async (data: AlertRuleVO) => {
  return await request.post({ url: '/saas/iot/alert/rule/create', data })
}

export const updateAlertRule = async (data: AlertRuleVO) => {
  return await request.put({ url: '/saas/iot/alert/rule/update', data })
}

export const deleteAlertRule = async (id: number) => {
  return await request.delete({ url: '/saas/iot/alert/rule/delete?id=' + id })
}

// ============ 事件 ============

export const getAlertEventPage = async (params: any) => {
  return await request.get({ url: '/saas/iot/alert/event/page', params })
}

// ============ 测试通知 ============

/** 给当前租户的群机器人 Webhook 发一条测试消息，验证 webhook 配得对不对 */
export const testAlertNotify = async () => {
  return await request.post({ url: '/saas/iot/alert/test-notify' })
}
