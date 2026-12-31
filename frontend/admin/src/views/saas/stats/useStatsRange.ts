/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { ref } from 'vue'
import { formatDate } from '@/utils/formatTime'

/**
 * 统计页共用的日期区间
 *
 * 五个页面的筛选条是同一套东西（默认本月、几个固定快捷区间），
 * 各写一遍的结果是：某一页默认到「上月末」、另一页默认到「今天」，
 * 老板在页面之间来回点时看到的统计口径都不一样。
 *
 * 默认值刻意和后端保持一致：不传日期时后端按「本月 1 号 ~ 今天」算，
 * 前端这里也初始化成同一个区间，避免出现「页面显示 10-01~10-31、后端只算到 10-28」
 * 这种对不上的情况。
 */

/** 默认区间：本月 1 号 ~ 今天，yyyy-MM-dd */
export const defaultStatsRange = (): string[] => {
  const today = new Date()
  const first = new Date(today.getFullYear(), today.getMonth(), 1)
  return [formatDate(first, 'YYYY-MM-DD'), formatDate(today, 'YYYY-MM-DD')]
}

/**
 * 快捷区间：本月 / 上月 / 近 30 天 / 近 90 天 / 今年
 *
 * 不含「今天/昨天」：那是流水页的需求，统计最少看一个月才有意义。
 * 近 90 天对项目和库存有意义（施工周期长、滞销判定要 60 天），所以留着。
 */
export const statsShortcuts = [
  {
    text: '本月',
    value: () => {
      const today = new Date()
      return [new Date(today.getFullYear(), today.getMonth(), 1), today]
    }
  },
  {
    text: '上月',
    value: () => {
      const today = new Date()
      return [
        new Date(today.getFullYear(), today.getMonth() - 1, 1),
        new Date(today.getFullYear(), today.getMonth(), 0)
      ]
    }
  },
  {
    text: '近 30 天',
    value: () => {
      const today = new Date()
      const start = new Date()
      start.setDate(today.getDate() - 29)
      return [start, today]
    }
  },
  {
    text: '近 90 天',
    value: () => {
      const today = new Date()
      const start = new Date()
      start.setDate(today.getDate() - 89)
      return [start, today]
    }
  },
  {
    text: '今年',
    value: () => {
      const today = new Date()
      return [new Date(today.getFullYear(), 0, 1), today]
    }
  }
]

/**
 * 区间状态 + 转请求参数
 *
 * 用户清空日期选择器时 dateRange 会变成 null，这里两个字段就是 undefined，
 * 后端会退回「本月」—— 与默认值一致，不会突然变成「全量」。
 */
export const useStatsRange = () => {
  const dateRange = ref<string[]>(defaultStatsRange())

  const rangeParams = () => ({
    startDate: dateRange.value?.[0],
    endDate: dateRange.value?.[1]
  })

  return { dateRange, rangeParams }
}
