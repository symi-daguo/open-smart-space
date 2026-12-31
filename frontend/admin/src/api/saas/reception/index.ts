/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

export interface ReceptionVO {
  id?: string
  receptionNo?: string
  customerId?: string
  projectId?: string
  projectName?: string
  customerName: string
  mobile?: string
  source?: string
  status?: number
  statusLabel?: string
  budgetMin?: number
  budgetMax?: number
  houseType?: string
  areaSqm?: number
  decisionMaker?: string
  demand?: string
  priority?: number
  ownerUserId?: string
  deptId?: string
  nextAction?: string
  remark?: string
  createTime?: string
  updateTime?: string
  requirement?: RequirementVO | null
  transcripts?: TranscriptVO[]
  transcriptCount?: number
}

export interface RequirementVO {
  id?: string
  receptionId?: string
  customerId?: string
  planId?: string
  budgetMin?: number
  budgetMax?: number
  houseType?: string
  rooms?: string
  areaSqm?: number
  stylePref?: string
  smartFocus?: string
  painPoints?: string
  decisionMaker?: string
  decisionRole?: string
  timeline?: string
  mustHave?: string
  excludeItems?: string
  confirmStatus?: number
  confirmStatusLabel?: string
  confirmedTime?: string
  remark?: string
  updateTime?: string
}

export interface RequirementPlanDraftVO {
  planId: string
  planNo?: string
  planName?: string
  reused?: boolean
  planStatus?: number
  requirementId?: string
  receptionId?: string
  customerId?: string
  receptionStatus?: number
  receptionStatusLabel?: string
}

export interface TranscriptVO {
  id?: string
  receptionId?: string
  provider?: string
  audioName?: string
  audioUrl?: string
  transcript?: string
  editedTranscript?: string
  summary?: string
  status?: number
  statusLabel?: string
  errorMsg?: string
  durationSec?: number
  createTime?: string
  updateTime?: string
}

export interface ReceptionStatsVO {
  total: number
  pending: number
  following: number
  convertedToPlan: number
  won: number
  lost: number
  requirementDraft: number
  requirementConfirmed: number
}

export interface JourneyItemVO {
  type: string
  typeLabel: string
  id?: string
  no?: string
  title?: string
  statusLabel?: string
  amount?: number
  extra?: string
  time?: string
}

export interface CustomerJourneyVO {
  customerId: string
  customerName: string
  phoneMasked?: string
  itemCount: number
  items: JourneyItemVO[]
}

/** 客户问答归档条目 */
export interface QaArchiveVO {
  id?: string | number
  customerId?: string | number
  customerName?: string
  projectId?: string | number
  projectName?: string
  receptionId?: string | number
  source?: string
  sourceLabel?: string
  question?: string
  answer?: string
  createTime?: string
}

export const getReceptionPage = (params: any) =>
  request.get({ url: '/saas/customer/reception/page', params })

export const getReception = (id: string) =>
  request.get({ url: '/saas/customer/reception/get', params: { id } })

export const createReception = (data: ReceptionVO) =>
  request.post({ url: '/saas/customer/reception/create', data })

export const updateReception = (data: ReceptionVO) =>
  request.put({ url: '/saas/customer/reception/update', data })

export const deleteReception = (id: string) =>
  request.delete({ url: '/saas/customer/reception/delete', params: { id } })

export const getReceptionStats = (deptId?: string) =>
  request.get({ url: '/saas/customer/reception/stats', params: deptId ? { deptId } : {} })

export const getRequirement = (receptionId: string) =>
  request.get({ url: '/saas/customer/reception/requirement', params: { receptionId } })

export const saveRequirement = (data: RequirementVO) =>
  request.post({ url: '/saas/customer/reception/requirement/save', data })

/** 由已确认的需求确认单生成/复用方案草稿；silent 由页面统一按错误码处理（如草稿已删除二次确认） */
export const generateRequirementPlanDraft = (id: string, force = false) =>
  request.post<RequirementPlanDraftVO>({
    url: `/saas/customer/requirement/${id}/plan-draft`,
    data: { force },
    silent: true
  })

export const getTranscripts = (receptionId: string) =>
  request.get({ url: '/saas/customer/reception/transcripts', params: { receptionId } })

export const transcribeReception = (data: any) =>
  request.post({ url: '/saas/customer/reception/transcribe', data })

/**
 * 上传音频文件并转写（multipart）
 * 字段：receptionId、file、audioName（可选）
 */
export const uploadReceptionAudio = async (formData: FormData) => {
  const res: any = await request.upload({
    url: '/saas/customer/reception/transcribe/upload',
    data: formData
  })
  return res?.data as TranscriptVO
}

export const getQaArchivePage = (params: any) =>
  request.get({ url: '/saas/customer/qa-archive/page', params })

export const createQaArchive = (data: any) =>
  request.post({ url: '/saas/customer/qa-archive/create', data })

export const updateTranscript = (data: any) =>
  request.put({ url: '/saas/customer/reception/transcript/update', data })

export const deleteTranscript = (id: string) =>
  request.delete({ url: '/saas/customer/reception/transcript/delete', params: { id } })

export const getCustomerJourney = (customerId: string) =>
  request.get({ url: '/saas/customer/reception/journey', params: { customerId } })
export const getReceptionReview = (receptionId: string) =>
  request.get({ url: '/saas/customer/reception/review/get', params: { receptionId } })

export const saveReceptionReview = (data: any) =>
  request.post({ url: '/saas/customer/reception/review/save', data })

export const completeReceptionReviewTask = (id: string) =>
  request.put({ url: '/saas/customer/reception/review/task/complete', params: { id } })
