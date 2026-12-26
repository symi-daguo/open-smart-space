/**
 * 配置浏览器本地存储的方式，可直接存储对象数组。
 */

import WebStorageCache from 'web-storage-cache'

type CacheType = 'localStorage' | 'sessionStorage'

export const CACHE_KEY = {
  // 用户相关
  ROLE_ROUTERS: 'roleRouters',
  USER: 'user',
  VisitTenantId: 'visitTenantId',
  // 系统设置
  IS_DARK: 'isDark',
  LANG: 'lang',
  THEME: 'theme',
  // 主题持久化键（设置抽屉保存后刷新可恢复；保留 THEME 仅用于兼容清理旧缓存）
  THEME_V2: 'THEME_V2',
  // 主题中用户显式自定义过的部分（primary / menu / header），与 THEME 一起写入
  THEME_CUSTOM_PARTS: 'themeCustomParts',
  LAYOUT: 'layout',
  CURRENT_SIZE: 'currentSize',
  FIXED_MENU: 'fixedMenu',
  // 侧栏折叠状态（仅桌面端写入）
  COLLAPSE: 'collapse',
  DICT_CACHE: 'dictCache',
  // 登录表单
  LoginForm: 'loginForm',
  TenantId: 'tenantId'
}

export const useCache = (type: CacheType = 'localStorage') => {
  const wsCache: WebStorageCache = new WebStorageCache({
    storage: type
  })

  return {
    wsCache
  }
}

export const deleteUserCache = () => {
  const { wsCache } = useCache()
  wsCache.delete(CACHE_KEY.USER)
  wsCache.delete(CACHE_KEY.ROLE_ROUTERS)
  wsCache.delete(CACHE_KEY.VisitTenantId)
  // 注意，不要清理 LoginForm 登录表单
}
