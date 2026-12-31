/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 交付册页码口径（唯一实现）
 *
 * <p>规则：封面不编号，正文从 01 开始，且只算启用的页。
 * 与 ShareDeck（分享页册子）、PlanReader（全屏演示）、print.vue（导出 PDF）一致。
 *
 * <p>为什么必须抽出来：编辑器预览曾经直接用 pages 下标和 pages.length，
 * 9 页（1 封面 + 8 正文）时第一张正文页脚显示 `02 / 09`，导出 PDF 却是
 * `01 / 08` —— 客户在网页上和纸上看到两套页码，一眼就露。
 */
export interface NumberablePage {
  type: string
  enabled?: boolean
}

export interface PageNumbering {
  /** 页型 → 0 基序号（DocPagePreview 内部会 +1 并补零） */
  index: Record<string, number>
  /** 正文页总数：不含封面、不含停用页 */
  total: number
}

export const pageNumbering = (pages: NumberablePage[]): PageNumbering => {
  const index: Record<string, number> = {}
  let total = 0
  for (const p of pages) {
    if (p.enabled === false || p.type === 'cover') {
      continue
    }
    index[p.type] = total++
  }
  return { index, total }
}
