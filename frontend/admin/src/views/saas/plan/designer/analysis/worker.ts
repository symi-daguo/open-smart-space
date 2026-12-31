/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— Worker 入口
 *
 * 接收 { id, kind, payload }，调用对应纯函数内核，回传 { id, ok, result|error, elapsedMs }。
 * 不引用 DOM 类型；不持有跨请求可变状态。
 */

import { computeIlluminance } from './illuminance'
import { computeWifi } from './wifi'

export type AnalysisWorkerKind = 'illuminance' | 'wifi'

export interface AnalysisWorkerRequest {
  id: string
  kind: AnalysisWorkerKind
  payload: unknown
}

export interface AnalysisWorkerReply {
  id: string
  ok: boolean
  result?: unknown
  error?: string
  elapsedMs?: number
}

const ctx = self as unknown as {
  onmessage: ((event: { data: AnalysisWorkerRequest }) => void) | null
  postMessage: (message: AnalysisWorkerReply) => void
}

ctx.onmessage = (event) => {
  const { id, kind, payload } = event.data
  const started = performance.now()
  try {
    const result =
      kind === 'illuminance'
        ? computeIlluminance(payload as Parameters<typeof computeIlluminance>[0])
        : computeWifi(payload as Parameters<typeof computeWifi>[0])
    const elapsedMs = performance.now() - started
    ctx.postMessage({ id, ok: true, result, elapsedMs })
  } catch (err) {
    const error = err instanceof Error ? err.message : String(err)
    ctx.postMessage({ id, ok: false, error })
  }
}
