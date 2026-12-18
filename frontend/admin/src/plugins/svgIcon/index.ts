/**
 * SVG 雪碧图注册（virtual:svg-icons-register）。
 *
 * <p>2026-11-18：原来这里还静态 import 了 ep / fa / fa-solid 三套 iconify 数据并 addCollection，
 * 而 @/plugins/iconify.ts 又动态 import 了同样三套 —— 既双重注册，又把约 1.2MB 图标硬压进首包。
 * 现在图标集统一由 iconify.ts 管（动态 import + mount 前 await），这里只留雪碧图注册。
 */
import 'virtual:svg-icons-register'

/**
 * 图标是否可用相关导出（与上游 2026.11 的 Icon.vue 对齐）。
 *
 * 本项目图标由 `@/plugins/iconify.ts` 在 mount 前本地注册，不发外网 Iconify 请求，
 * 因此等价「离线图标」模式：未注册的图标用占位，不请求 api.iconify.design。
 */
import { iconLoaded } from '@iconify/vue'

export const isOfflineIcon = true

export const isIconAvailable = (name?: string) => !!name && iconLoaded(name)

const warnedIcons = new Set<string>()
export const warnUnavailableIcon = (name?: string) => {
  if (!import.meta.env.DEV || !name || warnedIcons.has(name)) return
  warnedIcons.add(name)
  console.warn(`[Icon] 图标未在本地注册 "${name}"：请在 @/plugins/iconify.ts 中注册该图标集`)
}
