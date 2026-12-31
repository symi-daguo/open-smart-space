/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'
import { updateFile } from '@/api/infra/file'

/**
 * 电子合同：印章 / 模板 / 合同
 *
 * 后端接口按约定实现（/saas/contract/*、/saas/contract/seal/*、/saas/contract/template/*），
 * 后端并行开发中，字段以后端回报为准 —— 这里所有列表接口都做了「数组 / {list}」兼容，
 * JSON 字段（fields / baseImages）也兼容「字符串」和「已解析对象」两种返回。
 */

type TagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

// ==================== 枚举 ====================

/** 印章类型：1 企业公章 2 合同章 3 个人签名章 */
export const SEAL_TYPE: Record<number, string> = {
  1: '企业公章',
  2: '合同章',
  3: '个人签名章'
}

/** 合同状态：1 草稿 2 待签署 3 已签署 4 已作废 */
export const CONTRACT_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '草稿', type: 'info' },
  2: { label: '待签署', type: 'warning' },
  3: { label: '已签署', type: 'success' },
  4: { label: '已作废', type: 'danger' }
}

/** 模板字段类型：只有三种，够用且好渲染 */
export type ContractFieldType = 'text' | 'date' | 'amount'

export const CONTRACT_FIELD_TYPES: Record<ContractFieldType, string> = {
  text: '文本',
  date: '日期',
  amount: '金额'
}

// ==================== 类型 ====================

export interface SealVO {
  id?: number
  name: string
  /** 1 企业公章 2 合同章 3 个人签名章 */
  type: number
  imageUrl?: string
  /** 图片原始像素宽高，盖章时按比例缩放用 */
  width?: number
  height?: number
  /** 0-100，盖在 PDF 上的不透明度 */
  opacity?: number
  isDefault?: boolean
  createTime?: string
}

/**
 * 模板字段定义（对应后端 ContractFieldDef）
 *
 * coordMode = 'percent'：x / width 是页宽百分比，y / height 是页高百分比，
 * 原点在左上角、Y 向下；后端按 pdfX = x/100*pageW、pdfY = pageH - (y+height)/100*pageH 换算。
 * 选百分比是因为标注底图是 <img>，显示尺寸随布局变，而 PDF 页尺寸前端拿不到
 * （upload-pdf 只返回 { url, pageCount }），存绝对点必错。
 */
export interface TemplateFieldVO {
  /** 字段标识：英文/下划线，渲染 PDF 时按 key 从 fieldValues 取值 */
  key: string
  /** 显示名：合同表单里给用户看的标签 */
  label: string
  type: ContractFieldType
  /** 页码，从 1 开始 */
  page: number
  coordMode?: 'percent'
  /** 相对页宽的百分比 */
  x: number
  /** 相对页高的百分比，左上角原点 */
  y: number
  /** 相对页宽的百分比 */
  width: number
  /** 相对页高的百分比 */
  height: number
  /** 字号（PDF 点），留空后端按 10 */
  fontSize?: number
}

export interface ContractTemplateVO {
  id?: number
  name: string
  /** 模板编号，MB + 时间戳，后端生成 */
  templateNo?: string
  /** 模板 PDF 地址 */
  pdfUrl?: string
  pageCount?: number
  /** 每页的标注底图 {"1":"url"}；后端返回对象，兼容历史字符串 */
  baseImages?: Record<string, string> | string
  /** 字段定义；后端返回数组，兼容历史字符串 */
  fields?: TemplateFieldVO[] | string
  description?: string
  /** 1 启用 0 停用 */
  enabled?: number
  createTime?: string
}

export interface ContractVO {
  id?: number
  contractNo?: string
  title: string
  templateId?: number
  templateName?: string
  customerId?: number
  customerName?: string
  projectId?: number
  projectName?: string
  planId?: number
  /** 合同金额快照（建合同时取方案折后总额） */
  contractAmount?: number
  /** 1 草稿 2 待签署 3 已签署 4 已作废 */
  status?: number
  /** 后端给的状态文案，优先展示它 */
  statusLabel?: string
  /** 字段值 {"partyA":"张三"}，key 对应模板 fields[].key；后端返回对象，兼容字符串 */
  fieldValues?: Record<string, any> | string
  /** 未签署版 PDF */
  pdfUrl?: string
  /** 签章版 PDF（已签署才有） */
  signedPdfUrl?: string
  /** 签署后 PDF 的 SHA-256 */
  contentHash?: string
  prevHash?: string
  sealId?: number
  signerName?: string
  signTime?: string
  deptId?: number
  createTime?: string
}

export interface ContractSignPayload {
  id: number
  sealId?: number
  signPage: number
  /** 单位：PDF 点（72dpi），左下角原点，由前端按 A4 预设算好 */
  signX: number
  signY: number
  signW: number
  signH: number
  /** 手写签名图片地址（已上传到文件服务） */
  signatureImageUrl?: string
}

/** 合同收款汇总：合同额 / 已收 / 未收 */
export interface ContractPaymentVO {
  contractId: number
  contractNo?: string
  contractAmount?: number
  receivedAmount?: number
  /** 合同金额缺失时为 null，不要用 0 假装已收满 */
  unreceivedAmount?: number
}

export interface ContractVerifyVO {
  exists: boolean
  match: boolean
  contractNo?: string
  title?: string
  /** 存档的 SHA-256 */
  contentHash?: string
  /** 现读文件重算的 SHA-256 */
  actualHash?: string
  signTime?: string
  /** 结论文案，后端已写成人话 */
  remark?: string
}

export interface TemplatePdfUploadVO {
  url: string
  pageCount: number
}

// ==================== 电子印章 ====================

export const getSealList = async (): Promise<SealVO[]> => {
  const res: any = await request.get({ url: '/saas/contract/seal/list' })
  return (res?.list ?? res) || []
}

export const createSeal = async (data: SealVO) =>
  await request.post({ url: '/saas/contract/seal/create', data })

export const updateSeal = async (data: SealVO) =>
  await request.put({ url: '/saas/contract/seal/update', data })

export const deleteSeal = async (id: number) =>
  await request.delete({ url: '/saas/contract/seal/delete?id=' + id })

/** 设为默认，后端需保证互斥（同一租户只有一枚默认章） */
export const setDefaultSeal = async (id: number) =>
  await request.put({ url: '/saas/contract/seal/set-default?id=' + id })

// ==================== 合同模板 ====================

export const getTemplatePage = async (params: {
  pageNo: number
  pageSize: number
  name?: string
}) => await request.get({ url: '/saas/contract/template/page', params })

export const getTemplate = async (id: number): Promise<ContractTemplateVO> =>
  await request.get({ url: '/saas/contract/template/get?id=' + id })

export const createTemplate = async (data: ContractTemplateVO) =>
  await request.post({ url: '/saas/contract/template/create', data })

export const updateTemplate = async (data: ContractTemplateVO) =>
  await request.put({ url: '/saas/contract/template/update', data })

export const deleteTemplate = async (id: number) =>
  await request.delete({ url: '/saas/contract/template/delete?id=' + id })

/**
 * 预览模板 PDF
 *
 * 不走 VO 里的 pdfUrl：那是上传时写死的绝对地址（实测 http://127.0.0.1:48080/...），
 * 换域名/换机器就打不开；而且浏览器直接导航到接口不带 Authorization 头，会 401。
 * 这里由后端按 infra_file 反查内容以 inline 流返回，前端拿 blob 塞 iframe。
 */
export const downloadTemplatePdf = async (id: number): Promise<Blob> =>
  await request.download({ url: '/saas/contract/template/pdf', params: { id } })

/** 上传模板 PDF，后端解析页数后返回；前端拿页数决定标注器有几页 */
export const uploadTemplatePdf = async (file: File): Promise<TemplatePdfUploadVO> => {
  const form = new FormData()
  form.append('file', file)
  const res: any = await request.upload({
    url: '/saas/contract/template/upload-pdf',
    data: form
  })
  const body = res?.data ?? res ?? {}
  return {
    url: body.url || body.pdfUrl || '',
    pageCount: Number(body.pageCount) || 1
  }
}

// ==================== 电子合同 ====================

export const getContractPage = async (params: {
  pageNo: number
  pageSize: number
  keyword?: string
  status?: number
}) => await request.get({ url: '/saas/contract/page', params })

export const getContract = async (id: number): Promise<ContractVO> =>
  await request.get({ url: '/saas/contract/get?id=' + id })

/** 合同收款汇总：已收只算未冲正的收入凭证 */
export const getContractPaymentSummary = async (id: number): Promise<ContractPaymentVO> =>
  await request.get({ url: '/saas/contract/payment-summary', params: { id } })

export const createContract = async (data: ContractVO) =>
  await request.post({ url: '/saas/contract/create', data })

export const updateContract = async (data: ContractVO) =>
  await request.put({ url: '/saas/contract/update', data })

/** 生成 PDF 并回写 contentHash，签署前必须先调这个 */
export const generateContractPdf = async (
  id: number
): Promise<{ pdfUrl: string; contentHash: string }> => {
  const res: any = await request.post({ url: '/saas/contract/generate-pdf?id=' + id })
  return { pdfUrl: res?.pdfUrl || '', contentHash: res?.contentHash || '' }
}

export const signContract = async (data: ContractSignPayload) =>
  await request.post({ url: '/saas/contract/sign', data })

export const voidContract = async (id: number) =>
  await request.put({ url: '/saas/contract/void?id=' + id })

export const verifyContract = async (contractNo: string): Promise<ContractVerifyVO> =>
  await request.get({ url: '/saas/contract/verify', params: { contractNo } })

/** 下载合同 PDF：拦截器对 blob 直接返回数据本身 */
export const downloadContract = async (id: number): Promise<Blob> =>
  await request.download({ url: '/saas/contract/download', params: { id } })

// ==================== 通用附件上传 ====================

/**
 * 上传一张图到文件服务，返回可直接访问的 url
 *
 * 印章图、模板标注底图、手写签名三处共用；走 infra 的文件上传，
 * 不自己拼请求，认证/租户头由 axios 拦截器统一带。
 */
export const uploadContractAsset = async (file: File): Promise<string> => {
  const res: any = await updateFile({ file })
  const body = res?.data ?? res
  return typeof body === 'string' ? body : body?.url || ''
}
