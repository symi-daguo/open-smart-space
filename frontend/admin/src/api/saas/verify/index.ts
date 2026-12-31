/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'
import { getTenantId } from '@/utils/auth'

export interface VerifyBatchVO {
  id?: number
  name: string
  bizType?: number
  bizRef?: string
  count?: number
  remark?: string
}

export interface VerifyCodeVO {
  id: number
  batchId: number
  code: string
  status: number
  usedTime?: string
  usedBy?: string
  usedRemark?: string
}

export const getBatchList = async () => request.get({ url: '/saas/verify/batch/list' })

/** 生成批次：单次 1~10000 个，8 位大写字母+数字 */
export const generateBatch = async (data: VerifyBatchVO) =>
  request.post({ url: '/saas/verify/batch/generate', data })

export const getCodeList = async (batchId: number) =>
  request.get({ url: '/saas/verify/code/list?batchId=' + batchId })

export const getStatistics = async (batchId: number) =>
  request.get({ url: '/saas/verify/statistics?batchId=' + batchId })

/**
 * 核销
 *
 * 这个端点是匿名的（现场扫码端没有后台登录态），所以租户要放在请求体里。
 * 后台页面直接用当前登录租户，避免运营在 A 租户核销到 B 租户的码。
 */
export const consumeCode = async (code: string, usedBy?: string, remark?: string) =>
  request.post({
    url: '/saas/verify/consume',
    // 单租户部署时登录流程不写 TenantId 缓存，getTenantId() 会是 undefined，
    // 后端校验「租户不能为空」直接拒。这里兜底为 1 —— 本项目当前就是单租户（tenant_id=1）。
    // 将来上多租户时，把兜底去掉、确认登录流程会写缓存即可。
    data: { tenantId: getTenantId() || 1, code, usedBy, remark }
  })

export const invalidateCode = async (id: number) =>
  request.put({ url: '/saas/verify/code/invalidate?id=' + id })

export const resetCode = async (id: number) => request.put({ url: '/saas/verify/code/reset?id=' + id })

export const deleteCode = async (id: number) => request.delete({ url: '/saas/verify/code/delete?id=' + id })

export const deleteBatch = async (batchId: number) =>
  request.delete({ url: '/saas/verify/batch/delete?batchId=' + batchId })
