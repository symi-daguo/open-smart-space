/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 项目签约 API
 *
 * 单独一个文件而不是塞进 api/saas/project/index.ts：
 * 那个文件已经 390+ 行（项目 + 模板 + 验收 + 派工 + 巡检），
 * 签约是一条独立链路（对着合同域），混进去之后改它的人要同时看两套状态机。
 */

type TagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

/**
 * 签约状态：1 未签约 2 签约中 3 已签约
 *
 * 与后端 prj_project.sign_status 一一对应。
 * 「有没有签过」看 contractId 是不是空，不是看这里 —— 但列表页只需要展示，
 * 展示口径用 signStatus 就够，别在模板里写两套判断。
 */
export const PROJECT_SIGN_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '未签约', type: 'info' },
  2: { label: '签约中', type: 'warning' },
  3: { label: '已签约', type: 'success' }
}

export interface ProjectSignPayload {
  projectId: number
  templateId: number
  title: string
  /** key 对应合同模板 fields[].key */
  fieldValues: Record<string, any>
}

export interface ProjectSignResult {
  projectId: number
  /** 合同 id，用于拼「去签署」的跳转链接 */
  contractId: number
  contractNo: string
  title?: string
  signStatus: number
}

export interface ProjectSignSummary {
  signedCount: number
  unsignedCount: number
  signingCount: number
  monthSignedCount: number
  signedAmount: number
}

export interface ProjectSignSyncResult {
  scannedCount: number
  confirmedCount: number
  pendingCount: number
}

/** 发起签约：后端建合同草稿并把项目置为签约中 */
export const signProject = async (data: ProjectSignPayload): Promise<ProjectSignResult> =>
  await request.post({ url: '/saas/project/sign', data })

/** 取消签约：仅签约中且合同未签署时可用（解绑，不代作废合同） */
export const cancelProjectSign = async (projectId: number) =>
  await request.put({ url: '/saas/project/sign/cancel', params: { projectId } })

/** 确认签约：合同签署成功后调用，项目置为已签约 */
export const confirmProjectSign = async (projectId: number) =>
  await request.put({ url: '/saas/project/sign/confirm', params: { projectId } })

/** 同步签约状态：扫「签约中」的项目，已签署的补记为已签约（补救入口） */
export const syncProjectSign = async (): Promise<ProjectSignSyncResult> =>
  await request.post({ url: '/saas/project/sign/sync' })

/** 签约看板 */
export const getProjectSignSummary = async (): Promise<ProjectSignSummary> =>
  await request.get({ url: '/saas/project/sign/summary' })

/**
 * 可用的合同模板（启用中），签约弹窗第一步的下拉
 *
 * 走 /saas/project/sign/templates 而不是合同模块的 /template/page：
 * 那个端点的权限点是 saas:contract:template:query，只有签约权限的业务员调不动，
 * 表现为「下拉永远空、以为没配模板」。这个端点归签约自己，返回里带字段定义。
 */
export const getSignTemplateList = async (): Promise<any[]> => {
  const res: any = await request.get({ url: '/saas/project/sign/templates' })
  return Array.isArray(res) ? res : res?.list ?? []
}
