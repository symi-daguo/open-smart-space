/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 知识库接入方式
 *
 * builtin：文档/向量存在自己的 PostgreSQL（pgvector），不依赖外部服务
 * weknora：把检索转发给品牌方自建的 WeKnora 服务
 */
export const KB_PROVIDERS = {
  builtin: { label: '内置引擎', tip: '文档存在自己的 PostgreSQL 里，不依赖外部服务' },
  weknora: { label: '外部 WeKnora', tip: '对接已有的 WeKnora 服务' }
}

/** 知识库配置（Key 只回掩码，不可用于调用） */
export interface BrandKbConfigVO {
  id?: number
  /** 归属品牌；null / 不传 表示全租户公共知识库 */
  brandId?: number | string | null
  /**
   * true = 把归属品牌清空（改回公共库）。
   * brandId=null 和「字段没传」后端反序列化后都是 null，区分不了，所以要这个显式标记。
   */
  clearBrandId?: boolean
  brandName?: string
  /** 接入方式：builtin / weknora，缺省按 weknora 处理（历史数据） */
  provider?: string
  name: string
  baseUrl?: string
  apiKeyMasked?: string
  hasApiKey?: boolean
  weknoraTenantId?: string
  knowledgeBaseIds?: string[]
  enabled?: boolean
  remark?: string
  createTime?: string
  /** 仅提交用：留空表示不修改已有 Key */
  apiKey?: string
}

/**
 * 内置知识库文档状态
 *
 * 0 待解析 → 1 解析中 → 2 向量化中 → 3 就绪；4 失败 / 5 扫描件不支持 是终态。
 * 前三个是「还在跑」，列表页据此决定要不要开轮询。
 */
export const KB_DOC_STATUS = {
  0: { label: '待解析', type: 'info' as const },
  1: { label: '解析中', type: 'primary' as const },
  2: { label: '向量化中', type: 'primary' as const },
  3: { label: '就绪', type: 'success' as const },
  4: { label: '失败', type: 'danger' as const },
  5: { label: '扫描件不支持', type: 'warning' as const }
}

/** 仍在后台处理中的状态（列表页轮询判断用） */
export const KB_DOC_PENDING_STATUS = [0, 1, 2]

export interface KbDocumentVO {
  id?: number | string
  brandId?: number | string | null
  brandName?: string
  name: string
  fileUrl?: string
  fileType?: string
  fileSize?: number
  pageCount?: number
  charCount?: number
  chunkCount?: number
  status?: number
  statusLabel?: string
  errorMsg?: string
  /** 后端是 Boolean：true 参与检索 / false 暂停 */
  enabled?: boolean
  /** 已配 embedding 但该文档分块无向量 → 需重建后才能进入语义检索 */
  needsRebuild?: boolean
  createTime?: string
}

export interface KbEmbeddingConfigVO {
  /** qwen / siliconflow / openai / custom */
  provider?: string
  baseUrl?: string
  /** 仅提交用：留空表示不修改已有 Key */
  apiKey?: string
  apiKeyMasked?: string
  hasApiKey?: boolean
  model?: string
  /** 向量维度，后端固定校验 1024（与 kb_chunk.embedding 的 vector(1024) 一致） */
  dimensions?: number
  /** 单次请求条数，后端上限 10 */
  batchSize?: number
  /** 后端是 smallint：1 启用 / 0 停用 */
  enabled?: number
  /**
   * true = 已配置且启用且维度正确，可向量建库；false = 关键词模式。
   * 后端默认配置（id=null）ready=false；接口失败时前端按 false 兜底，不报错。
   */
  ready?: boolean
  remark?: string
  updateTime?: string
}

export interface KbImportRespVO {
  total?: number
  imported?: number
  skipped?: number
  failed?: number
  messages?: string[]
}

export interface BrandKbAskVO {
  configId: number
  query: string
  /** 续会话：首次提问不传，后端创建后回传，之后每次都要带 */
  sessionId?: string | number
}

export interface BrandKbAnswerVO {
  answer: string
  costMs?: number
  /** 本轮所属会话 id：首次提问不传、后端创建后回传，后续提问带上它才能续到同一会话 */
  sessionId?: string | number
  /** 本轮检索方式：vector = 语义向量检索；keyword = 关键词检索（embedding 未就绪或文档未重建） */
  retrievalMode?: 'vector' | 'keyword'
  /** 检索方式文案（后端返回，原样展示） */
  retrievalModeLabel?: string
  references?: {
    title?: string
    content?: string
    knowledgeTitle?: string
    score?: number
    headingPath?: string
  }[]
}

export const getKbConfigPage = (params: any) => request.get({ url: '/saas/kb/config/page', params })

export const getKbEnabledConfigs = (brandId?: number) =>
  request.get({ url: '/saas/kb/config/enabled', params: { brandId } })

export const createKbConfig = (data: BrandKbConfigVO) =>
  request.post({ url: '/saas/kb/config/create', data })

export const updateKbConfig = (data: BrandKbConfigVO) =>
  request.put({ url: '/saas/kb/config/update', data })

export const deleteKbConfig = (id: number) =>
  request.delete({ url: '/saas/kb/config/delete', params: { id } })

export const testKbConfig = (id: number) =>
  request.get({ url: '/saas/kb/config/test', params: { id } })

export const askKb = (data: BrandKbAskVO) =>
  request.post({ url: '/saas/kb/ask', data, timeout: 95000 })

// ==================== 内置引擎：文档管理 ====================

export const getKbDocPage = (params: any) => request.get({ url: '/saas/kb/doc/page', params })

export const getKbDoc = (id: number | string) =>
  request.get({ url: '/saas/kb/doc/get', params: { id } })

/**
 * 上传一份文档
 *
 * 后端只落文件 + 建记录就返回 docId，解析与向量化在后台异步跑，
 * 所以这里拿到 id 不代表「已可用」，列表页要靠状态轮询跟进。
 */
export const uploadKbDoc = async (file: File, brandId?: number | string | null, name?: string) => {
  const formData = new FormData()
  formData.append('file', file)
  if (brandId !== undefined && brandId !== null && brandId !== '') {
    formData.append('brandId', String(brandId))
  }
  if (name) formData.append('name', name)
  const res: any = await request.upload({ url: '/saas/kb/doc/upload', data: formData })
  return res.data as number
}

export const deleteKbDoc = (id: number | string) =>
  request.delete({ url: '/saas/kb/doc/delete', params: { id } })

export const rebuildKbDoc = (id: number | string) =>
  request.post({ url: '/saas/kb/doc/rebuild', params: { id } })

/** 导出全部文档元数据（ndjson 文件流），拦截器对 blob 直接返回数据本身 */
export const exportKbDoc = async (params?: any): Promise<Blob> =>
  await request.download({ url: '/saas/kb/doc/export', params })

export const importKbDoc = async (file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  const res: any = await request.upload({ url: '/saas/kb/doc/import', data: formData })
  return res.data as KbImportRespVO
}

// ==================== 内置引擎：向量化配置 ====================

export const getKbEmbedding = () => request.get({ url: '/saas/kb/embedding/get' })

export const saveKbEmbedding = (data: KbEmbeddingConfigVO) =>
  request.put({ url: '/saas/kb/embedding/save', data })

/** 测试连接：后端返回一句中文结论，前端原样展示，不做二次判断 */
export const testKbEmbedding = () => request.get({ url: '/saas/kb/embedding/test', timeout: 30000 })
