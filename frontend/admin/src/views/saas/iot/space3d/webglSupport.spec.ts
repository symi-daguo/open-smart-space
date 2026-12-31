/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * WebGL2 探测 / 上下文状态归约 / 降级文案纯函数单测。
 * 模块不依赖 Vue / three 与 DOM，可在无浏览器环境运行。
 */

import { describe, expect, it } from 'vitest'
import {
  probeWebgl2,
  reduceWebglState,
  isFallbackState,
  fallbackCopy
} from './webglSupport'

describe('probeWebgl2 能力探测', () => {
  it('无画布元素时判定为不支持', () => {
    expect(probeWebgl2(null).supported).toBe(false)
    expect(probeWebgl2(undefined).supported).toBe(false)
  })

  it('getContext 返回 null 时判定为不支持，并给出中文原因', () => {
    const result = probeWebgl2({} as HTMLCanvasElement, () => null)
    expect(result.supported).toBe(false)
    expect(result.reason).toBeTruthy()
  })

  it('getContext 返回非空上下文时判定为支持', () => {
    const result = probeWebgl2({} as HTMLCanvasElement, () => ({} as RenderingContext))
    expect(result.supported).toBe(true)
    expect(result.reason).toBeNull()
  })

  it('getContext 抛异常时不向外抛出，判定为不支持', () => {
    const result = probeWebgl2({} as HTMLCanvasElement, () => {
      throw new Error('boom')
    })
    expect(result.supported).toBe(false)
  })
})

describe('上下文状态归约', () => {
  it('丢失 → lost；恢复 → restored', () => {
    expect(reduceWebglState('ok', 'lost')).toBe('lost')
    expect(reduceWebglState('lost', 'restored')).toBe('restored')
    expect(reduceWebglState('ok', 'restored')).toBe('restored')
    expect(reduceWebglState('lost', 'lost')).toBe('lost')
  })

  it('isFallbackState 仅 ok 为正常', () => {
    expect(isFallbackState('ok')).toBe(false)
    expect(isFallbackState('unavailable')).toBe(true)
    expect(isFallbackState('lost')).toBe(true)
    expect(isFallbackState('restored')).toBe(true)
  })
})

describe('降级文案', () => {
  const forbidden = ['Chrome', 'Safari', 'Firefox', 'Edge', 'Chromium']

  it.each(['unavailable', 'lost', 'restored'] as const)('%s 态标题 / 正文 / 提示 / 重试按钮齐全，且不含第三方品牌词', (state) => {
    const copy = fallbackCopy(state)
    expect(copy.title).toBeTruthy()
    expect(copy.body).toBeTruthy()
    expect(copy.hint).toBeTruthy()
    expect(copy.retryLabel).toBeTruthy()
    const text = `${copy.title}${copy.body}${copy.hint}${copy.retryLabel}`
    forbidden.forEach((word) => expect(text).not.toContain(word))
  })

  it('不可用态提示侧栏与 2D 数据仍可用', () => {
    const copy = fallbackCopy('unavailable')
    expect(copy.title).toContain('WebGL2')
    expect(copy.body).toMatch(/侧栏|列表/)
  })

  it('丢失态标题点明上下文已丢失', () => {
    expect(fallbackCopy('lost').title).toContain('上下文已丢失')
  })
})
