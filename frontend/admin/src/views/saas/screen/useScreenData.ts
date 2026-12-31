/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 大屏数据聚合
 *
 * 两种运行状态（同一份代码）：
 *   有登录态（办公室/店长在后台里看）→ 设备 + 能耗 + 工单 + 项目，全套
 *   无登录态（局域网电视直接打开 /screen）→ 只有后端公开接口给的聚合数字
 *
 * 为什么不在无登录时也去拉 stats 接口：
 * 那些接口要登录（返回 401 业务码），拉了也是空，还会在控制台刷一堆错。
 * 更关键的是安全边界：数据从哪个入口进来，就该由哪个入口的权限决定。
 *
 * 组件显示开关读后端的 screen_widget_config（后台可改），不在前端写死。
 */
import { ref, onUnmounted } from 'vue'
import request from '@/config/axios'
import * as StatsApi from '@/api/saas/stats'
import { getTenantId, setTenantId } from '@/utils/auth'

const REFRESH_MS = 60_000

export interface WidgetItem {
  key: string
  type: string
  label: string
  configJson?: string
}

export function useScreenData(projectId?: string | null) {
  const loading = ref(true)
  const updatedAt = ref('')
  const failed = ref(false)
  /** 电视没登录、地址又没带 token：明确提示需要分享链接，而不是展示一排 0 */
  const needsToken = ref(false)

  /** 有登录态时才去拉需要鉴权的数据 */
  const loggedIn = ref(false)

  // 组件开关：后端公开接口只返回「启用的」，所以拿到就代表要显示
  const widgets = ref<WidgetItem[]>([])
  const enabledKeys = ref<Set<string>>(new Set())

  // 设备 + 用电（公开接口就有）
  const deviceCount = ref(0)
  const deviceOnline = ref(0)
  const onlineRate = ref(0)
  const instanceCount = ref(0)
  const instanceOnline = ref(0)
  const domainStats = ref<{ domain: string; count: number; onlineCount: number }[]>([])

  const energy = ref<any>({})

  // 设备状态（哪些灯开着、空调在运行）
  const deviceStatus = ref<any>({})
  const storeName = ref('')

  // 仅登录态：工单与项目
  const aftersale = ref<any>({})
  const workbench = ref<any>({})

  let timer: number | undefined

  /** 大屏分享 token：电视地址形如 /screen?token=xxx，拿到后缓存，刷新页面不用再带 */
  const shareToken = ref('')

  function resolveShareToken(): string {
    const fromUrl = new URLSearchParams(window.location.search).get('token')
    if (fromUrl) {
      localStorage.setItem('SCREEN_SHARE_TOKEN', fromUrl)
      return fromUrl
    }
    return localStorage.getItem('SCREEN_SHARE_TOKEN') || ''
  }

  /** 卡片配置解析出来的取数参数 */
  const cfgProjectId = ref<string | null>(null)
  const cfgDomains = ref<string[]>([])

  /**
   * 把后台配的 configJson 解析成取数参数。
   *
   * 数据范围（projectId）取「第一个非空的」——整页共用一套范围，
   * 因为概览接口是一次性返回整页数据的。真要让每张卡片看不同门店，
   * 得把接口拆成按卡片调用，那会把一个请求变成五六个，4核4G 上不划算。
   */
  function applyWidgetConfig(list: WidgetItem[]) {
    let pid: string | null = null
    let domains: string[] = []
    for (const w of list) {
      if (!w.configJson) continue
      try {
        const cfg = JSON.parse(w.configJson)
        // 雪花 id 是 19 位，超过 JS 安全整数，保留字符串透传，不能 Number()
        if (pid == null && cfg.projectId) pid = String(cfg.projectId)
        if (!domains.length && Array.isArray(cfg.domains)) domains = cfg.domains
      } catch { /* 配错了就当没配，不影响其他卡片 */ }
    }
    cfgProjectId.value = pid
    cfgDomains.value = domains
  }

  /** 配置是否已拉到；未拉到前默认全显（避免首屏空白），拉到空配置则全部关闭以展示空状态引导 */
  const widgetsLoaded = ref(false)
  function isOn(key: string) {
    if (!widgetsLoaded.value) return true
    return enabledKeys.value.has(key)
  }

  /**
   * 免登录场景下补租户 ID
   *
   * 后端的租户拦截器会给每条 SQL 补 tenant_id，而 axios 只在 getTenantId() 有值时才带
   * tenant-id 头。电视上没登录，这个缓存是空的 → 请求不带租户 → 后端查不到数据 → 大屏全 0。
   * 用 setTenantId 而不是手写 localStorage：它内部是 web-storage-cache 的结构，
   * 手写格式不对会读不出来。
   */
  function ensureTenant() {
    if (!getTenantId()) {
      const def = Number(import.meta.env.VITE_APP_DEFAULT_TENANT_ID || 1)
      setTenantId(def)
    }
  }

  async function load() {
    ensureTenant()
    shareToken.value = resolveShareToken()
    const hasLogin = !!localStorage.getItem('ACCESS_TOKEN')
    loggedIn.value = hasLogin
    /*
     * 登录态预览大屏：公开接口只认分享 token（不认 Authorization），
     * 不带 token 会 401，widgetsLoaded 保持 false 进而误把全部卡片显示出来。
     * 因此登录且地址/缓存里没有 token 时，先取（不存在时后端自动生成）当前租户 token。
     */
    if (hasLogin && !shareToken.value) {
      try {
        const st: any = await request.get({ url: '/saas/screen/config/share-token' })
        const tok = st?.token || ''
        if (tok) {
          shareToken.value = tok
          localStorage.setItem('SCREEN_SHARE_TOKEN', tok)
        }
      } catch { /* 取不到 token 时按原逻辑走，避免阻塞大屏 */ }
    }
    /*
     * 公开接口虽然不需要登录，但必须带分享 token 才能取到本租户数据。
     * 两头都没有时直接停下：继续请求只会拿到 401 / 空对象，页面显示一排 0，
     * 电视前的人会以为「系统没数据」，看不出其实是地址少了 ?token=。
     */
    if (!hasLogin && !shareToken.value) {
      needsToken.value = true
      failed.value = false
      loading.value = false
      return
    }
    needsToken.value = false
    // 公开接口不再靠 tenant-id 请求头取数，必须带分享 token
    const tokenParam = shareToken.value ? { token: shareToken.value } : {}
    try {
      // 1) 组件开关（免登录）——公开接口自行处理错误态，silent 避免每个请求弹一次全局 toast
      const w = await request
        .get({ url: '/saas/screen/public/widgets', params: tokenParam, silent: true })
        .catch(() => null)
      if (!Array.isArray(w) && !hasLogin) {
        // 免登录且带 token 仍被拒：说明分享 token 无效或已停用，进入遮罩并停止后续请求
        localStorage.removeItem('SCREEN_SHARE_TOKEN')
        shareToken.value = ''
        needsToken.value = true
        failed.value = false
        loading.value = false
        return
      }
      if (Array.isArray(w)) {
        widgets.value = w
        enabledKeys.value = new Set(w.map((x: WidgetItem) => x.key))
        applyWidgetConfig(w)
        // 只有拿到合法配置才置 loaded：请求失败时保持 false，isOn 默认全显，避免误判成空态
        widgetsLoaded.value = true
      }

      // 2) 设备 + 能耗（免登录）
      // URL 上的 projectId 优先（便于临时看某个门店），否则用后台配的范围
      const scope = projectId ? { projectId } : (cfgProjectId.value ? { projectId: cfgProjectId.value } : {})
      const ov = await request
        .get({ url: '/saas/screen/public/overview', params: { ...tokenParam, ...scope }, silent: true })
        .catch(() => null)
      if (ov) {
        deviceCount.value = Number(ov.deviceCount || 0)
        deviceOnline.value = Number(ov.deviceOnline || 0)
        onlineRate.value = Number(ov.deviceOnlineRate || 0)
        instanceCount.value = Number(ov.instanceCount || 0)
        instanceOnline.value = Number(ov.instanceOnline || 0)
        domainStats.value = ov.domainStats || []
        energy.value = ov
      }

      // 3) 设备状态（免登录）—— 电视最想看到「哪些灯还开着」
      const dst = await request
        .get({
          url: '/saas/screen/public/devices',
          params: { ...tokenParam, ...scope, ...(cfgDomains.value.length ? { domains: cfgDomains.value.join(',') } : {}) },
          silent: true
        })
        .catch(() => null)
      if (dst) deviceStatus.value = dst

      // 4) 登录态才拉工单与项目（这两个接口要鉴权）
      if (loggedIn.value) {
        const [kpi, wb] = await Promise.all([
          StatsApi.getAftersaleStats({}).catch(() => null),
          StatsApi.getStatsWorkbench().catch(() => null)
        ])
        if (kpi?.kpi) aftersale.value = kpi.kpi
        if (wb) workbench.value = wb
      }

      failed.value = !ov
      updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
    } finally {
      loading.value = false
    }
  }

  function start() {
    load()
    timer = window.setInterval(load, REFRESH_MS)
  }

  onUnmounted(() => {
    if (timer) window.clearInterval(timer)
  })

  return {
    loading, failed, updatedAt, loggedIn, needsToken, shareToken,
    widgets, widgetsLoaded, isOn,
    deviceCount, deviceOnline, onlineRate, instanceCount, instanceOnline, domainStats,
    energy, storeName, deviceStatus, cfgProjectId, cfgDomains,
    aftersale, workbench,
    load, start
  }
}
