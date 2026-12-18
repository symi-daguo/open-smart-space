import request from '@/config/axios'

export interface ModuleVO {
  code: string
  name: string
  path: string
  enabled: boolean
  sort: number
  core: boolean
  defaultEnabled: boolean
  description: string
  dependsOn: string[]
  blockedBy: string[]
}

/** 板块清单（含当前租户开关） */
export const getModuleList = () => request.get<ModuleVO[]>({ url: '/saas/module/list' })

/** 修改板块开关 / 排序 */
export const updateModule = (data: { code: string; enabled: boolean; sort?: number }) =>
  request.put({ url: '/saas/module/update', data })

/** 恢复默认开关 */
export const resetModules = () => request.post({ url: '/saas/module/reset' })