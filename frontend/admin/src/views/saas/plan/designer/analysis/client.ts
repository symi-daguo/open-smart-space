/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * v1.0.13 专业分析内核 —— 主线程调用封装
 *
 * - Worker 懒创建（module Worker），按 id 匹配 Promise；不缓存结果、不跨请求共享可变状态；
 * - 环境无 Worker 或创建失败时退化为同步计算兜底，保证单测与老环境可用；
 * - terminateAnalysisWorker() 释放 Worker 并清理待决请求。
 */

import { computeIlluminance } from './illuminance'
import { computeWifi } from './wifi'
import type {
  IlluminanceInput,
  IlluminanceResult,
  WifiInput,
  WifiResult
} from './types'
import type { AnalysisWorkerKind, AnalysisWorkerReply, AnalysisWorkerRequest } from './worker'

let worker: Worker | null = null
let seq = 0
const pending = new Map<string, { resolve: (value: never) => void; reject: (error: Error) => void }>()

function ensureWorker(): Worker | null {
  if (typeof Worker === 'undefined') return null
  if (worker) return worker
  try {
    worker = new Worker(new URL('./worker.ts', import.meta.url), { type: 'module' })
    worker.onmessage = (event: MessageEvent<AnalysisWorkerReply>) => {
      const message = event.data
      const entry = pending.get(message.id)
      if (!entry) return
      pending.delete(message.id)
      if (message.ok) {
        entry.resolve(message.result as never)
      } else {
        entry.reject(new Error(message.error || '分析计算失败'))
      }
    }
    worker.onerror = (event) => {
      pending.forEach((entry) => entry.reject(new Error(event.message || '分析 Worker 异常')))
      pending.clear()
    }
  } catch {
    worker = null
  }
  return worker
}

function run<K extends AnalysisWorkerKind, I, R>(
  kind: K,
  payload: I,
  sync: () => R
): Promise<R> {
  const w = ensureWorker()
  if (!w) return Promise.resolve(sync())
  seq += 1
  const id = `analysis-${seq}`
  return new Promise<R>((resolve, reject) => {
    pending.set(id, { resolve: resolve as (value: never) => void, reject })
    const request: AnalysisWorkerRequest = { id, kind, payload }
    w.postMessage(request)
  })
}

/** 运行照度模拟（Worker 不可用时同步兜底）。 */
export function runIlluminance(input: IlluminanceInput): Promise<IlluminanceResult> {
  return run('illuminance', input, () => computeIlluminance(input))
}

/** 运行 WiFi 热力分析（Worker 不可用时同步兜底）。 */
export function runWifi(input: WifiInput): Promise<WifiResult> {
  return run('wifi', input, () => computeWifi(input))
}

/** 终止 Worker 并清理待决请求。 */
export function terminateAnalysisWorker(): void {
  if (worker) {
    worker.terminate()
    worker = null
  }
  pending.clear()
}
