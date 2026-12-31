/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import type { ProjectTaskVO } from '@/api/saas/project'

/**
 * 项目模块纯逻辑工具：看板列映射 / 计数 / 时间轴几何 / 待办文案。
 * 不依赖 Vue，便于单独复核；组件只做状态与渲染。
 */

// ============ 任务看板 ============

/** 看板列：0 待处理 / 1 进行中 / 2 已完成（后端任务状态 2/3/4 都归入已完成列） */
export const BOARD_COLUMNS = [
  { key: 'todo', label: '待处理', status: 0 },
  { key: 'doing', label: '进行中', status: 1 },
  { key: 'done', label: '已完成', status: 2 }
] as const

/** 任务状态 → 看板列下标（0/1/2）；空值按待处理 */
export const boardColumnOf = (status?: number): number => {
  const s = status ?? 0
  if (s <= 0) return 0
  return s === 1 ? 1 : 2
}

export interface BoardCount {
  todo: number
  doing: number
  done: number
}

/** 按三列统计任务数，计数随拖拽同步的唯一口径 */
export const countByBoard = (tasks: ProjectTaskVO[]): BoardCount => ({
  todo: tasks.filter((t) => boardColumnOf(t.status) === 0).length,
  doing: tasks.filter((t) => boardColumnOf(t.status) === 1).length,
  done: tasks.filter((t) => boardColumnOf(t.status) === 2).length
})

/** 待办文案：stageName · action；缺任一信息或无待办时返回兜底文案 */
export const nextTaskLabel = (nextTask?: ProjectTaskVO | null): string =>
  nextTask?.stageName && nextTask?.action ? `${nextTask.stageName} · ${nextTask.action}` : '暂无待办'

/** 本地乐观更新：把指定任务状态改成目标值，返回新数组（不改入参） */
export const moveTaskStatus = (
  tasks: ProjectTaskVO[],
  taskId: number | string,
  status: number
): ProjectTaskVO[] => tasks.map((t) => (t.id === taskId ? { ...t, status } : t))

// ============ 时间轴 ============

/** 解析日期串（LocalDate / LocalDateTime）；非法或空值返回 null，不编造日期 */
export const parseTs = (value?: string | number | null): number | null => {
  if (value === null || value === undefined || value === '') return null
  const d = new Date(typeof value === 'number' ? value : String(value).replace(/-/g, '/'))
  return Number.isNaN(d.getTime()) ? null : d.getTime()
}

export interface TimelineBar {
  task: ProjectTaskVO
  left: number
  width: number
  /** 只有一个时间点时画圆点，不画区间条 */
  point: boolean
}

export interface TimelineResult {
  planned: TimelineBar[]
  unplanned: ProjectTaskVO[]
  /** 项目级时间范围（毫秒时间戳）；任一缺失为 null */
  rangeStart: number | null
  rangeEnd: number | null
}

const clampPercent = (v: number) => Math.min(100, Math.max(0, v))

/**
 * 生成时间轴条目：
 *  - 只有真实 startTime / endTime 才画条；都没有进「未排期」列表；
 *  - 区间条按项目真实计划范围定位；只有一个时间点画圆点；
 *  - 项目范围缺失时，退而用任务自身日期范围，仍缺日期的任务不强行定位。
 */
export const buildTimeline = (
  tasks: ProjectTaskVO[],
  rangeStartRaw?: string | null,
  rangeEndRaw?: string | null
): TimelineResult => {
  let rangeStart = parseTs(rangeStartRaw)
  let rangeEnd = parseTs(rangeEndRaw)

  const planned: TimelineBar[] = []
  const unplanned: ProjectTaskVO[] = []

  if (rangeStart === null || rangeEnd === null || rangeEnd <= rangeStart) {
    // 项目未排期：用任务日期自身推导一个展示范围
    const stamps = tasks.flatMap((t) => [parseTs(t.startTime), parseTs(t.endTime)]).filter((x): x is number => x !== null)
    if (stamps.length > 0) {
      rangeStart = Math.min(...stamps)
      rangeEnd = Math.max(...stamps)
    } else {
      rangeStart = null
      rangeEnd = null
    }
  }

  for (const task of tasks) {
    const start = parseTs(task.startTime)
    const end = parseTs(task.endTime)
    if (start === null && end === null) {
      unplanned.push(task)
      continue
    }
    if (rangeStart === null || rangeEnd === null || rangeEnd <= rangeStart) {
      // 仍没有可展示的范围：圆点按 50% 占位，不编造区间
      planned.push({ task, left: 50, width: 0, point: true })
      continue
    }
    const lo = start ?? end
    const hi = end ?? start
    const span = rangeEnd - rangeStart
    const left = clampPercent(((lo - rangeStart) / span) * 100)
    const width = clampPercent(Math.max(((hi - lo) / span) * 100, 0))
    planned.push({ task, left, width, point: end === null || start === null })
  }

  return { planned, unplanned, rangeStart, rangeEnd }
}
