/**
 * 生成请求编号（幂等键）
 *
 * 优先使用浏览器原生 crypto.randomUUID；不可用（旧内核 / 非安全上下文）时
 * 退化为时间戳 + 随机串，保证同一次内容重试复用同一个编号、内容变化后换新编号。
 */
export function newRequestId(): string {
  try {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
      return crypto.randomUUID()
    }
  } catch {
    // 继续走降级方案
  }
  const rand = Math.random().toString(36).slice(2, 10)
  return `${Date.now().toString(36)}-${rand}`
}
