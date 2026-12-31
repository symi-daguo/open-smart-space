/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 交付册「客户文案净化」与「交付前预检」的纯函数层。
 *
 * 零依赖、零副作用、不 import 任何 UI 库 / 接口层：既能在 Vue 组件里调，
 * 也能被 node 转译后直接跑自测（见交付说明里的 4 个断言）。
 *
 * 设计依据（只读参考版）：
 *  - 参考版做法 —— 客户可见文本在「渲染层」统一净化一次，
 *    而不是 4 个调用点各自处理，漏掉的那处往往正是客户直接看到的页面；
 *  - PlanStudio.tsx:1812-1838 —— 管理端交付前预检逐页「点名」还有哪些内部语句，
 *    只报不静默净化、不硬拦，改不改由门店自己决定。
 */

/**
 * 内部语句标记词。
 *
 * 刻意收得很窄：只列「一看就是没做完」的词，不写「补充 / 核实 / 后续」这类
 * 会误伤正常承诺句的宽泛词。宁可少杀一句，也不要洗掉客户该看的内容。
 */
export const INTERNAL_MARKERS: readonly string[] = [
  '待确认',
  '暂无',
  'TBD',
  '待补',
  '待定',
  'XXX'
]

/** 判定「一段文本里有没有任一内部标记词」。英文标记大小写不敏感。 */
const hasMarker = (s: string): boolean => {
  const lower = s.toLowerCase()
  return INTERNAL_MARKERS.some((m) => lower.includes(m.toLowerCase()))
}

/**
 * 句子 / 短语边界。
 *
 * 只列中文句读与换行（外加不含歧义的英文 ; ! ?），**刻意不放英文句点 . 与逗号 ,**：
 * 81.4 ㎡ 的小数点、¥12,800 的千分位都以它们分隔，放进切句符会在混合句里
 * 把数字切碎（虽然拼接后能还原，但没必要冒这个险）。
 * 捕获组是为了 split 后分隔符仍留在结果数组里、能原样拼回。
 */
const SEGMENT_BOUNDARY = /([。！？；，、;!?\n]+)/

/**
 * 客户可见文本：把「含内部标记词的句子 / 短语」剔除，其余原样保留。
 *
 * ★ 裸数字、面积、价格绝对不能动：
 *   - 整串不含任何标记词时走「快路径」原样返回（连一个字符都不 trim），
 *     「6 个空间」「81.4 ㎡」「31 个点位」「¥12,800」全部走这里；
 *   - 判定只看「含不含标记词」，不写任何会匹配数字的正则 —— 项目里
 *     PlanShareDataBuilder#stripPrices 已经因为「洗掉裸数字」返工过一次。
 *
 * 含标记时才按句子 / 短语切开：命中标记词的整段（连同它后面的那个分隔符，
 * 避免留下尾随标点）丢掉，剩下的原样拼回。整串都是标记 → 返回空串，
 * 由调用方决定折叠还是隐藏，绝不退回原文（退回等于把内部语句又发给客户）。
 */
export function customerText(s: string): string {
  if (typeof s !== 'string' || s === '') {
    return ''
  }
  if (!hasMarker(s)) {
    return s
  }
  const parts = s.split(SEGMENT_BOUNDARY)
  const kept: string[] = []
  // split 带捕获组 → 偶数位是文本段、奇数位是分隔符，成对处理
  for (let i = 0; i < parts.length; i += 2) {
    const text = parts[i]
    if (!text || hasMarker(text)) {
      continue
    }
    kept.push(text + (parts[i + 1] || ''))
  }
  return kept
    .join('')
    .trim()
    .replace(/[。！？；，、;!?\n]+$/, '')
    .trim()
}

/** 预检命中的一条问题。 */
export interface PreflightIssue {
  /** 0-based，与 pages 下标一致；界面显示时 +1 */
  pageIndex: number
  /** 页型标识（DocPageVO.type） */
  pageType: string
  /** 命中的字段名：heading / subtitle / body / quote / bullets */
  field: string
  /** 命中的原文片段，截 60 字 */
  text: string
}

/** scanDocPages 只需要页的这几个字段，用局部结构描述，避免 import 接口层。 */
interface ScanPage {
  type?: string
  enabled?: boolean
  heading?: string
  subtitle?: string
  body?: string
  quote?: string
  bullets?: string[]
}

const STRING_FIELDS = ['heading', 'subtitle', 'body', 'quote'] as const
const SNIPPET_LEN = 60

/**
 * 交付前预检：逐页点名还有哪些内部语句，只报不拦、不静默净化。
 *
 * 跳过 enabled === false 的停用页（门店已明确关掉、不会交付客户，点名是噪音），
 * 但**不跳过封面**。这里与 ShareDeck.vue:84-86 的网页排版口径刻意不同：
 * 那边为了不在网页上留一张大色块而跳过封面，是「网页怎么排」的问题；
 * 册子与 PDF 里封面照样是第一页，封面写了「待确认」客户一样看得到，
 * 管理端预检必须把它一并点出来。预检关心的是「还有没有没做完的文案」，
 * 不是「这一页在网页上要不要显示」。
 */
export function scanDocPages(
  pages: readonly ScanPage[] | null | undefined
): PreflightIssue[] {
  const issues: PreflightIssue[] = []
  if (!Array.isArray(pages)) {
    return issues
  }
  pages.forEach((page, pageIndex) => {
    if (!page || page.enabled === false) {
      return
    }
    const pageType = page.type || ''
    for (const field of STRING_FIELDS) {
      const v = page[field]
      // 字段可能为空 / undefined：先判空，绝不把空值丢给 hasMarker
      if (typeof v === 'string' && v && hasMarker(v)) {
        issues.push({
          pageIndex,
          pageType,
          field,
          text: v.slice(0, SNIPPET_LEN)
        })
      }
    }
    const bullets = page.bullets
    if (Array.isArray(bullets)) {
      for (const b of bullets) {
        if (typeof b === 'string' && b && hasMarker(b)) {
          issues.push({
            pageIndex,
            pageType,
            field: 'bullets',
            text: b.slice(0, SNIPPET_LEN)
          })
        }
      }
    }
  })
  return issues
}
