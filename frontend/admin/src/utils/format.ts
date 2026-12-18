/**
 * 数值/金额格式化统一入口
 *
 * 为什么要有这个文件：
 *   改之前「千分位 + 两位小数」这件事在自研区有三个独立的复制粘贴版本
 *   （finance/balance、finance/voucher、finance/flow 各一份 formatAmount），
 *   统计看板里还有 7 处直接裸调 Number(x).toLocaleString('zh-CN', {...})。
 *   散着写的后果是：改一处漏两处，某个页面金额显示成 "1234.5"、
 *   另一处显示成 "1,234.50"，用户会觉得系统不靠谱。
 *
 * 约定：
 *   - 金额、数量、成本这类要右对齐比较的，一律 formatAmount（固定两位小数）
 *   - 计数、条数、件数这类不带小数的，用 formatCount
 *   - 百分比用 formatPercent
 *   - 不要再在页面里写 toLocaleString('zh-CN', ...)，也不要手写 toFixed + 正则加逗号
 */

/** 空值统一显示成 '-'，别显示 '0' 或 'NaN' */
const EMPTY = '-'

const toNum = (value?: number | string | null): number | null => {
  if (value === null || value === undefined || value === '') return null
  const n = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(n) ? n : null
}

/**
 * 金额格式化：千分位 + 固定两位小数
 * 1234.5 → '1,234.50'；null → '-'
 */
export const formatAmount = (value?: number | string | null): string => {
  const n = toNum(value)
  if (n === null) return EMPTY
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

/**
 * 整数计数：千分位，不带小数
 * 12589 → '12,589'；null → '-'
 */
export const formatCount = (value?: number | string | null): string => {
  const n = toNum(value)
  if (n === null) return EMPTY
  return Math.round(n).toLocaleString('zh-CN')
}

/**
 * 百分比：保留两位小数
 * 0.1234 → '12.34%'；传 12.34 且 alreadyPercent=true → '12.34%'
 */
export const formatPercent = (
  value?: number | string | null,
  alreadyPercent = false
): string => {
  const n = toNum(value)
  if (n === null) return EMPTY
  const pct = alreadyPercent ? n : n * 100
  return `${pct.toFixed(2)}%`
}

/**
 * 带货币符号的金额，默认人民币
 * 1234.5 → '¥1,234.50'
 */
export const formatMoney = (value?: number | string | null, symbol = '¥'): string => {
  const n = toNum(value)
  if (n === null) return EMPTY
  return `${symbol}${formatAmount(n)}`
}
