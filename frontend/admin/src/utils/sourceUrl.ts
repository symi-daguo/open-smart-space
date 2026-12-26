/**
 * 开源仓库地址归一化与链接派生
 *
 * <p>页脚「源代码 / AGPL-3.0 许可」统一从这里取链接：构建时可用
 * `VITE_APP_SOURCE_URL` 覆盖仓库地址；未配置或非法时回退代码内默认仓库，
 * 避免把空串或尾部斜杠拼进 LICENSE 链接。
 */

/** 默认公开仓库（与 .env.prod 中 VITE_APP_SOURCE_URL 保持一致） */
export const DEFAULT_SOURCE_URL = 'https://github.com/symi-daguo/open-smart-space'

/** 去掉地址尾部斜杠，空白 / 非 http(s) 地址一律回退默认仓库 */
export function getSourceUrl(): string {
  const raw = String(import.meta.env.VITE_APP_SOURCE_URL || '').trim()
  if (!raw || !/^https?:\/\//i.test(raw)) {
    return DEFAULT_SOURCE_URL
  }
  return raw.replace(/\/+$/, '')
}

/** LICENSE 页面链接：`${sourceUrl}/blob/main/LICENSE` */
export function getLicenseUrl(): string {
  return `${getSourceUrl()}/blob/main/LICENSE`
}

export default { getSourceUrl, getLicenseUrl, DEFAULT_SOURCE_URL }
