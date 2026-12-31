/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { ADVICE, DIMENSIONS, MENTORS, QUESTIONS, type DimKey, type Mentor } from './data'

export interface DimScore {
  key: DimKey
  name: string
  hint: string
  raw: number
  max: number
  value: number
}

export interface Level {
  name: string
  desc: string
}

export interface DiagnosisResult {
  scores: DimScore[]
  total: number
  level: Level
  strongest: DimScore
  weakest: DimScore[]
  mentor: Mentor
  advices: string[]
}

// 理论满分按「每题该维度的最高选项分」累加，而不是题数 × 3。
// 理由：有些题跨维度计分（如第 9 题同时给 team 与 digital 加分），
// 用固定值会让归一化结果超过 100。
function maxScoreOf(key: DimKey): number {
  return QUESTIONS.reduce((sum, q) => {
    const best = q.options.reduce((m, o) => Math.max(m, o.score[key] ?? 0), 0)
    return sum + best
  }, 0)
}

export function levelOf(total: number): Level {
  if (total >= 80) return { name: '领先', desc: '体系已经跑通，重点是把经验固化成可复制的标准。' }
  if (total >= 60) return { name: '成熟', desc: '主干流程齐全，短板集中在个别环节，补上就能明显提效。' }
  if (total >= 40) return { name: '成型', desc: '能接单能交付，但依赖个人经验，标准化是当前最大的杠杆。' }
  return { name: '起步', desc: '关键动作还没成形，先补最弱的一项，比同时改六项更有效。' }
}

function mentorOf(weakest: DimKey[]): Mentor {
  const set = new Set(weakest)
  if (set.has('solution') || set.has('product')) return MENTORS[0]
  if (set.has('delivery') || set.has('team')) return MENTORS[1]
  return MENTORS[2]
}

/**
 * @param answers 每题选中的选项下标；未作答用 -1 表示
 */
export function diagnose(answers: number[]): DiagnosisResult {
  const raw: Record<DimKey, number> = {
    product: 0,
    solution: 0,
    delivery: 0,
    customer: 0,
    team: 0,
    digital: 0,
  }

  QUESTIONS.forEach((q, i) => {
    const picked = answers[i]
    if (picked == null || picked < 0) return
    const option = q.options[picked]
    if (!option) return
    for (const [k, v] of Object.entries(option.score)) {
      raw[k as DimKey] += v ?? 0
    }
  })

  const scores: DimScore[] = DIMENSIONS.map((d) => {
    const max = maxScoreOf(d.key)
    const value = max > 0 ? Math.round((raw[d.key] / max) * 100) : 0
    return { key: d.key, name: d.name, hint: d.hint, raw: raw[d.key], max, value }
  })

  const total = Math.round(scores.reduce((s, d) => s + d.value, 0) / scores.length)
  const sorted = [...scores].sort((a, b) => a.value - b.value)
  const weakest = sorted.slice(0, 2)
  const strongest = sorted[sorted.length - 1]

  return {
    scores,
    total,
    level: levelOf(total),
    strongest,
    weakest,
    mentor: mentorOf(weakest.map((w) => w.key)),
    advices: weakest.map((w) => ADVICE[w.key]),
  }
}
