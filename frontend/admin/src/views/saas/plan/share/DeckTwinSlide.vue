<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="dts" :class="{ 'is-embed': embedded, 'is-loading': loading }">
    <!-- 3D 画布 -->
    <div ref="canvasHost" class="dts__canvas"></div>
    <div class="dts__vignette"></div>

    <!-- 顶部信息条 -->
    <header class="dts__top">
      <div class="dts__brand">
        <span class="dts__brand-dot"></span>
        <span class="dts__brand-name">{{ planName || '智能空间方案' }}</span>
        <span class="dts__brand-sep">/</span>
        <span class="dts__brand-floor">{{ floorName }} · 3D 实景交互</span>
      </div>
      <div class="dts__badges">
        <span class="dts__badge" :class="modeBadgeClass">
          <Icon :icon="modeBadgeIcon" width="14" />
          {{ modeBadgeLabel }}
        </span>
        <span v-if="styleLabel" class="dts__badge dts__badge--ghost">{{ styleLabel }}</span>
      </div>
    </header>

    <!-- 加载 / 失败兜底 -->
    <div v-if="loading" class="dts__veil">
      <span class="dts__spinner"></span>
      <span>正在构建 3D 实景…</span>
    </div>
    <div v-else-if="errorText" class="dts__veil dts__veil--error">
      <Icon icon="mdi:cube-off-outline" width="30" />
      <strong>3D 场景暂不可用</strong>
      <span>{{ errorText }}</span>
      <button class="dts__btn dts__btn--primary" @click="retryInit">重新加载</button>
    </div>

    <!-- 右侧：选中设备 / 设备列表 -->
    <aside class="dts__panel">
      <template v-if="selectedItem">
        <div class="dts__panel-head">
          <div class="dts__panel-avatar" :class="{ 'is-on': !!visual.on }">
            <Icon :icon="currentIcon" width="20" />
          </div>
          <div class="dts__panel-meta">
            <strong class="dts__panel-name">{{ selectedItem.productName || '智能设备' }}</strong>
            <span class="dts__panel-room">{{ selectedRoomName }}</span>
          </div>
          <button class="dts__icon-btn" title="返回设备列表" @click="clearSelection">
            <Icon icon="mdi:close" width="16" />
          </button>
        </div>

        <div class="dts__status-row">
          <span class="dts__status-dot" :class="{ 'is-on': !!visual.on }"></span>
          <span class="dts__status-text">{{ visualStatusText }}</span>
          <span class="dts__source-tag" :class="visual.source === 'ha' ? 'is-ha' : 'is-local'">
            {{ visual.source === 'ha' ? 'HA 实时' : '本地虚拟' }}
          </span>
        </div>

        <!-- 设备专属动作 -->
        <div v-if="canControl" class="dts__controls">
          <!-- 灯 / 开关 / 风扇 / 影音 -->
          <template v-if="isLight">
            <button class="dts__power" :class="{ 'is-on': !!visual.on }" @click="togglePower">
              <Icon icon="mdi:power" width="18" />
              {{ visual.on ? '关闭灯光' : '打开灯光' }}
            </button>
            <label class="dts__field">
              <span class="dts__field-label">亮度 <em>{{ visual.on ? visual.brightnessPct ?? 90 : '--' }}%</em></span>
              <input
                type="range"
                min="5"
                max="100"
                step="5"
                :disabled="!visual.on || busy"
                :value="visual.brightnessPct ?? 90"
                @change="onBrightnessChange"
              />
            </label>
            <label class="dts__field">
              <span class="dts__field-label">
                色温 <em>{{ visual.on ? (visual.colorTempK ?? 4000) + 'K' : '--' }}</em>
              </span>
              <input
                type="range"
                min="2200"
                max="6500"
                step="100"
                :disabled="!visual.on || busy"
                :value="visual.colorTempK ?? 4000"
                @change="onColorTempChange"
              />
            </label>
            <div class="dts__chips">
              <button
                v-for="preset in colorPresets"
                :key="preset.k"
                class="dts__chip"
                :class="{ 'is-active': visual.on && Math.abs((visual.colorTempK ?? 4000) - preset.k) < 260 }"
                :disabled="!visual.on || busy"
                @click="control('turn_on', { color_temp_kelvin: preset.k })"
              >
                <i class="dts__swatch" :style="{ background: preset.color }"></i>
                {{ preset.label }}
              </button>
            </div>
          </template>

          <template v-else-if="isCover">
            <div class="dts__seg">
              <button
                class="dts__seg-btn"
                :class="{ 'is-active': (visual.positionPct ?? 0) >= 99 }"
                :disabled="busy"
                @click="control('open_cover')"
              >
                全开
              </button>
              <button class="dts__seg-btn" :disabled="busy" @click="control('stop_cover')">暂停</button>
              <button
                class="dts__seg-btn"
                :class="{ 'is-active': (visual.positionPct ?? 0) <= 0 }"
                :disabled="busy"
                @click="control('close_cover')"
              >
                全关
              </button>
            </div>
            <label class="dts__field">
              <span class="dts__field-label">开合度 <em>{{ visual.positionPct ?? 0 }}%</em></span>
              <input
                type="range"
                min="0"
                max="100"
                step="5"
                :disabled="busy"
                :value="visual.positionPct ?? 0"
                @change="onCoverChange"
              />
            </label>
          </template>

          <template v-else-if="isClimate">
            <div class="dts__climate-row">
              <button class="dts__round-btn" :disabled="busy || !visual.on" @click="bumpTemp(-1)">
                <Icon icon="mdi:minus" width="18" />
              </button>
              <div class="dts__temp">
                <strong>{{ visual.targetTemp != null ? visual.targetTemp : 26 }}℃</strong>
                <span>目标温度</span>
              </div>
              <button class="dts__round-btn" :disabled="busy || !visual.on" @click="bumpTemp(1)">
                <Icon icon="mdi:plus" width="18" />
              </button>
            </div>
            <div class="dts__chips">
              <button
                v-for="m in hvacModes"
                :key="m.id"
                class="dts__chip"
                :class="{ 'is-active': visual.on && visual.hvacMode === m.id }"
                :disabled="busy"
                @click="control('set_hvac_mode', { hvac_mode: m.id })"
              >
                {{ m.label }}
              </button>
            </div>
            <label class="dts__field">
              <span class="dts__field-label">风速</span>
              <div class="dts__chips">
                <button
                  v-for="f in fanModes"
                  :key="f.id"
                  class="dts__chip"
                  :class="{ 'is-active': visual.on && (visual.fanSpeed || 'auto') === f.id }"
                  :disabled="busy || !visual.on"
                  @click="control('set_fan_mode', { fan_mode: f.id })"
                >
                  {{ f.label }}
                </button>
              </div>
            </label>
          </template>

          <template v-else>
            <button class="dts__power" :class="{ 'is-on': !!visual.on }" @click="togglePower">
              <Icon icon="mdi:power" width="18" />
              {{ visual.on ? '关闭' : '打开' }}
            </button>
          </template>
        </div>
        <div v-else class="dts__readonly">
          <Icon icon="mdi:eye-outline" width="15" />
          只读监测点位（传感器 / 状态展示）
        </div>

        <!-- 设备 3D 造型选择 -->
        <div v-if="modelOptions.length > 1" class="dts__models">
          <span class="dts__field-label">
            <Icon icon="mdi:shape-outline" width="13" />
            3D 模型造型
          </span>
          <div class="dts__chips">
            <button
              v-for="opt in modelOptions"
              :key="opt.id"
              class="dts__chip"
              :class="{ 'is-active': currentModel === opt.id }"
              @click="chooseModel(opt.id)"
            >
              {{ opt.label }}
            </button>
          </div>
        </div>
      </template>

      <template v-else>
        <div class="dts__overview">
          <h3 class="dts__overview-title">在 3D 空间里体验真实交付效果</h3>
          <p class="dts__overview-desc">
            点击场景中的设备即可{{ allowDevice ? '实时控制' : '查看状态与动作' }}：灯光亮灭与调光、窗帘开合、空调气流与模式、
            开关面板指示灯都会同步响应。
          </p>
          <div class="dts__overview-stats">
            <span><strong>{{ deviceNodes.length }}</strong> 个设备</span>
            <span><strong>{{ rooms.length }}</strong> 个空间</span>
            <span><strong>{{ floorName }}</strong></span>
          </div>
          <div v-if="deviceNodes.length" class="dts__device-list">
            <button
              v-for="d in quickDevices"
              :key="d.nodeId"
              class="dts__device-row"
              @click="selectNode(d.nodeId)"
            >
              <span class="dts__device-icon" :class="{ 'is-on': !!d.on }">
                <Icon :icon="d.icon" width="15" />
              </span>
              <span class="dts__device-name">{{ d.name }}</span>
              <span class="dts__device-room">{{ d.room }}</span>
              <span class="dts__device-state" :class="{ 'is-on': !!d.on }">{{ d.state }}</span>
            </button>
          </div>
        </div>
      </template>
    </aside>

    <!-- 底部：场景预览 + 视角工具 -->
    <footer class="dts__bottom">
      <div v-if="scenes.length" class="dts__scenes">
        <span class="dts__scenes-label">
          <Icon icon="mdi:magic-staff" width="14" />
          场景预览
        </span>
        <button
          v-for="sc in scenes.slice(0, 4)"
          :key="sc.id"
          class="dts__scene-btn"
          :disabled="busy"
          @click="previewScene(sc)"
        >
          {{ sc.name }}
        </button>
      </div>
      <div class="dts__tools">
        <button class="dts__tool-btn" title="复位视角" @click="resetView">
          <Icon icon="mdi:video-3d" width="16" />
          <span>复位</span>
        </button>
        <button class="dts__tool-btn" :class="{ 'is-active': cutaway }" title="剖切墙体" @click="toggleCutaway">
          <Icon icon="mdi:scissors-cutting" width="16" />
          <span>剖切</span>
        </button>
        <button class="dts__tool-btn" title="全屏查看 3D" @click="emit('open-full')">
          <Icon icon="mdi:fullscreen" width="16" />
          <span>全屏 3D</span>
        </button>
      </div>
    </footer>

    <transition name="dts-fade">
      <div v-if="toast" class="dts__toast">{{ toast }}</div>
    </transition>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { Icon } from '@iconify/vue'
import { buildTwinManifest } from '../twin/manifest'
import { DOMAIN_ICON, classifyItem } from '../twin/subsystem'
import { TwinScene, type TwinPlanInput } from '../twin/scene'
import { loadThreeKit } from '../twin/three'
import { detectPlanStyle } from '../twin/autoLayout'
import { loadOfficeKit } from '../twin/officeKit'
import type { TwinManifest } from '../twin/types'
import { applyLocalControl } from '../viewer/scenePlayer'
import { controlSharedItem } from '@/api/saas/plan/share'
import type { DeviceVisual } from '@/api/saas/plan/designer'
import {
  deviceModelLabel,
  getDeviceModelOptions,
  loadDeviceModelPrefs,
  resolveDeviceModel,
  saveDeviceModelPrefs
} from '../twin/deviceModels'

const props = withDefaults(
  defineProps<{
    planName?: string
    planKey?: string
    floorplan: any
    rooms: any[]
    items: any[]
    walls?: any[]
    floors?: Array<{ id: any; name?: string; floorIndex?: number }>
    /** 分享 token：允许控制时用于免登录控制 */
    token?: string
    /** 分享是否开放设备操作 */
    allowDevice?: boolean
    /** 分享模式：1 演示（本地预演）/ 2 验收（可下真机） */
    mode?: number
    scenes?: any[]
    entityItemMap?: Record<string, any>
    /** 嵌入到查看器 embed=twin 时使用（去圆角、贴合容器） */
    embedded?: boolean
  }>(),
  {
    planName: '',
    planKey: '',
    walls: () => [],
    floors: () => [],
    token: '',
    allowDevice: false,
    mode: 1,
    scenes: () => [],
    entityItemMap: () => ({}),
    embedded: false
  }
)

const emit = defineEmits<{
  (e: 'ready'): void
  (e: 'open-full'): void
  (e: 'device-change', payload: { itemId: string; visual: DeviceVisual }): void
}>()

// ===== 本地可变的点位副本（控制后更新 deviceVisual，不污染父组件） =====
const localItems = shallowRef<any[]>([])
const cloneItems = (list: any[]) => JSON.parse(JSON.stringify(list || []))
localItems.value = cloneItems(props.items)

const floorName = computed(() => props.floorplan?.name || '当前楼层')
const rooms = computed(() => props.rooms || [])

// ===== manifest / 场景输入 =====
const built = computed(() =>
  buildTwinManifest({
    planId: props.floorplan?.planId ?? props.floorplan?.id ?? 'share',
    planName: props.planName || '',
    floorplan: props.floorplan,
    rooms: props.rooms || [],
    items: localItems.value,
    walls: props.walls || []
  })
)
const manifest = computed<TwinManifest>(() => built.value.manifest)
const planInput = computed<TwinPlanInput | null>(() =>
  props.floorplan
    ? {
        floorplan: props.floorplan,
        rooms: props.rooms || [],
        items: localItems.value,
        walls: props.walls || [],
        itemRoom: built.value.itemRoom
      }
    : null
)
const nodeMap = computed(() => new Map(manifest.value.nodes.map((n) => [n.id, n])))
const bindingByNode = computed(() => new Map((manifest.value.bindings || []).map((b) => [b.node_id, b])))
const itemByNode = computed(() => {
  const m = new Map<string, string>()
  for (const b of manifest.value.bindings || []) {
    if (b.options?.item_id != null) m.set(b.node_id, String(b.options.item_id))
  }
  return m
})
const nodeByItem = computed(() => {
  const m = new Map<string, string>()
  for (const [nodeId, itemId] of itemByNode.value.entries()) m.set(itemId, nodeId)
  return m
})
const roomNameById = computed(() => new Map((manifest.value.rooms || []).map((r) => [r.id, r.name])))
const systems = computed<Record<string, string>>(() => {
  const out: Record<string, string> = {}
  const itemById = new Map(localItems.value.map((it: any) => [String(it.id), it]))
  for (const n of manifest.value.nodes) {
    if (n.kind === 'room') continue
    const b = bindingByNode.value.get(n.id)
    const itemId = b?.options?.item_id
    const item = itemId ? itemById.get(String(itemId)) : null
    out[n.id] = classifyItem(item, b?.adapter)
  }
  return out
})
const deviceNodes = computed(() => manifest.value.nodes.filter((n) => n.kind !== 'room'))

const styleAutoDetected = computed<'home' | 'office'>(() =>
  detectPlanStyle({
    planName: props.planName || '',
    rooms: props.rooms || [],
    items: localItems.value
  })
)
const styleLabel = computed(() => (styleAutoDetected.value === 'office' ? '办公空间风格' : '家居空间风格'))

// ===== 设备列表（未选中时） =====
const quickDevices = computed(() =>
  deviceNodes.value.slice(0, 10).map((n) => {
    const itemId = itemByNode.value.get(n.id)
    const item = itemId ? localItems.value.find((it: any) => String(it.id) === itemId) : null
    const adapter = bindingByNode.value.get(n.id)?.adapter || 'switch'
    const v: DeviceVisual = item?.deviceVisual || {}
    return {
      nodeId: n.id,
      name: item?.productName || n.name || '设备',
      room: (n.room_id && roomNameById.value.get(n.room_id)) || '未归属',
      icon: DOMAIN_ICON[adapter] || DOMAIN_ICON.switch,
      on: !!v.on,
      state: v.stateText || (v.on ? '开' : '关')
    }
  })
)

// ===== 选中状态 =====
const selectedNodeId = ref<string | null>(null)
const selectedItemId = ref<string | null>(null)
const selectedItem = computed(() =>
  selectedItemId.value ? localItems.value.find((it: any) => String(it.id) === selectedItemId.value) || null : null
)
const selectedBinding = computed(() => (selectedNodeId.value ? bindingByNode.value.get(selectedNodeId.value) : null))
const selectedAdapter = computed(() => {
  const v: DeviceVisual = selectedItem.value?.deviceVisual || {}
  return (v.domain || selectedBinding.value?.adapter || 'switch').toLowerCase()
})
const selectedRoomName = computed(() => {
  const n = selectedNodeId.value ? nodeMap.value.get(selectedNodeId.value) : null
  return (n?.room_id && roomNameById.value.get(n.room_id)) || '未归属房间'
})
const currentIcon = computed(() => DOMAIN_ICON[selectedAdapter.value] || DOMAIN_ICON.switch)
const visual = computed<DeviceVisual>(() => selectedItem.value?.deviceVisual || {})
const isLight = computed(() => selectedAdapter.value === 'light')
const isCover = computed(() => selectedAdapter.value === 'cover')
const isClimate = computed(() => selectedAdapter.value === 'climate')
const ACTIONABLE = new Set(['light', 'cover', 'climate', 'switch', 'fan', 'media_player', 'lock', 'valve'])
const canControl = computed(() => ACTIONABLE.has(selectedAdapter.value) && visual.value.available !== false)

const hvacModes = [
  { id: 'cool', label: '制冷' },
  { id: 'heat', label: '制热' },
  { id: 'auto', label: '自动' },
  { id: 'off', label: '关闭' }
]
const fanModes = [
  { id: 'auto', label: '自动' },
  { id: 'low', label: '低' },
  { id: 'medium', label: '中' },
  { id: 'high', label: '高' }
]
const colorPresets = [
  { k: 2700, label: '暖光', color: PALETTE['ffcf8b'] },
  { k: 4000, label: '中性', color: PALETTE['fff4e2'] },
  { k: 6000, label: '冷白', color: PALETTE['dcecff'] }
]

const modeBadgeLabel = computed(() => {
  if (props.allowDevice && props.token) {
    return props.mode === 2 ? '验收模式 · 真实设备可控' : '演示模式 · 本地预演'
  }
  return '只读演示 · 本地虚拟'
})
const modeBadgeIcon = computed(() => {
  if (props.allowDevice && props.token) return props.mode === 2 ? 'mdi:home-assistant' : 'mdi:play-circle-outline'
  return 'mdi:cube-scan'
})
const modeBadgeClass = computed(() => ({
  'is-ha': props.allowDevice && props.token && props.mode === 2,
  'is-demo': props.allowDevice && props.token && props.mode !== 2
}))

const visualStatusText = computed(() => {
  const v = visual.value
  if (v.available === false) return v.unavailableReason || '设备离线'
  if (isClimate.value) {
    if (!v.on) return '关'
    const modeMap: Record<string, string> = { cool: '制冷', heat: '制热', auto: '自动', dry: '除湿', fan_only: '送风' }
    const mode = modeMap[v.hvacMode || 'cool'] || '制冷'
    const temp = v.targetTemp != null ? `${v.targetTemp}℃` : ''
    const fanMap: Record<string, string> = { auto: '自动风', low: '低风', medium: '中风', high: '高风' }
    const fan = v.fanSpeed && fanMap[v.fanSpeed] ? ` · ${fanMap[v.fanSpeed]}` : ''
    return `${mode}${temp ? ' · ' + temp : ''}${fan}`
  }
  if (isLight.value) return v.on ? `开 · ${v.brightnessPct ?? 90}%` : '关'
  if (isCover.value) {
    const pos = v.positionPct ?? 0
    return pos <= 0 ? '关' : pos >= 100 ? '全开' : `开 ${pos}%`
  }
  return v.stateText || (v.on ? '开' : '关')
})

// ===== 3D 场景 =====
const canvasHost = ref<HTMLElement | null>(null)
const loading = ref(true)
const errorText = ref('')
const ready = ref(false)
const cutaway = ref(true)
const busy = ref(false)
const toast = ref('')
let toastTimer = 0
let scene: TwinScene | null = null
let disposed = false

const modelPrefs = ref<Record<string, string>>({})
const storageKey = computed(() => props.planKey || String(props.floorplan?.planId ?? props.floorplan?.id ?? ''))
modelPrefs.value = loadDeviceModelPrefs(storageKey.value)

const modelOptions = computed(() => getDeviceModelOptions(selectedAdapter.value))
const currentModel = computed(() =>
  resolveDeviceModel(selectedAdapter.value, selectedItemId.value ? modelPrefs.value[selectedItemId.value] : '')
)

const notify = (msg: string) => {
  toast.value = msg
  window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => {
    toast.value = ''
  }, 2600)
}

const startScene = async () => {
  if (!canvasHost.value || disposed) return
  loading.value = true
  errorText.value = ''
  ready.value = false
  try {
    await loadThreeKit()
    const wantOffice = styleAutoDetected.value === 'office'
    let officeKit: any = null
    if (wantOffice) {
      try {
        officeKit = await loadOfficeKit()
      } catch {
        officeKit = null // 模型加载失败降级为程序化办公家具
      }
    }
    if (disposed || !canvasHost.value) return
    scene?.dispose()
    const quality = typeof window !== 'undefined' && window.innerWidth < 900 ? 'medium' : 'high'
    scene = new TwinScene({
      host: canvasHost.value,
      manifest: manifest.value,
      plan: planInput.value,
      systems: systems.value,
      quality,
      reducedMotion:
        typeof window !== 'undefined' && typeof window.matchMedia === 'function'
          ? window.matchMedia('(prefers-reduced-motion: reduce)').matches
          : false,
      deviceModels: modelPrefs.value,
      officeKit,
      callbacks: {
        onPick: (nodeId) => {
          if (!nodeId) {
            clearSelection()
            return
          }
          const node = nodeMap.value.get(nodeId)
          if (!node || node.kind === 'room') return
          selectNode(nodeId)
        },
        onHover: () => undefined,
        onFallback: (reason) => {
          if (disposed) return
          errorText.value = reason
          loading.value = false
        }
      }
    })
    await scene?.init()
    if (disposed) {
      scene?.dispose()
      scene = null
      return
    }
    loading.value = false
    ready.value = true
    cutaway.value = true
    emit('ready')
  } catch (err: any) {
    loading.value = false
    errorText.value = err?.message || '3D 场景初始化失败'
  }
}

const retryInit = () => {
  scene?.dispose()
  scene = null
  startScene()
}

// ===== 选择 / 点击 =====
const selectNode = (nodeId: string) => {
  const node = nodeMap.value.get(nodeId)
  if (!node || node.kind === 'room') return
  selectedNodeId.value = nodeId
  const iid = itemByNode.value.get(nodeId)
  selectedItemId.value = iid ? String(iid) : null
  scene?.setSelected(nodeId, true)
}

const clearSelection = () => {
  selectedNodeId.value = null
  selectedItemId.value = null
  scene?.setSelected(null, false)
}

// 从外部选中点位（父组件/测试用）
const selectItem = (itemId: string) => {
  const nodeId = nodeByItem.value.get(String(itemId))
  if (nodeId) selectNode(nodeId)
}

// ===== 设备控制 =====
const applyVisual = (itemId: string, next: DeviceVisual) => {
  localItems.value = localItems.value.map((it: any) =>
    String(it.id) === itemId ? { ...it, deviceVisual: { ...(it.deviceVisual || {}), ...next } } : it
  )
  scene?.applyStates(localItems.value)
  emit('device-change', { itemId, visual: next })
}

const control = async (service: string, data?: Record<string, any>) => {
  const item = selectedItem.value
  if (!item || busy.value) return
  if (visual.value.available === false) {
    notify('设备当前离线，暂不可控制')
    return
  }
  busy.value = true
  try {
    if (props.allowDevice && props.token) {
      const resp = await controlSharedItem(props.token, String(item.id), service, data)
      if (resp && resp.success === false) {
        notify(resp.message || '控制失败')
        return
      }
      if (resp?.visual) {
        applyVisual(String(item.id), resp.visual)
      } else {
        const next = applyLocalControl(item, { service, data })
        if (next) applyVisual(String(item.id), next)
      }
    } else {
      const next = applyLocalControl(item, { service, data })
      if (!next) {
        notify('该设备暂不支持此控制项')
        return
      }
      applyVisual(String(item.id), next)
    }
  } catch (err: any) {
    notify(err?.message || '控制失败，请稍后重试')
  } finally {
    busy.value = false
  }
}

const togglePower = () => {
  if (selectedAdapter.value === 'light') {
    if (visual.value.on) {
      control('turn_off')
    } else {
      control('turn_on', {
        brightness_pct: visual.value.brightnessPct ?? 90,
        color_temp_kelvin: visual.value.colorTempK ?? 4000
      })
    }
    return
  }
  if (selectedAdapter.value === 'climate') {
    if (visual.value.on) control('set_hvac_mode', { hvac_mode: 'off' })
    else control('set_hvac_mode', { hvac_mode: visual.value.hvacMode || 'cool' })
    return
  }
  control(visual.value.on ? 'turn_off' : 'turn_on')
}

const onBrightnessChange = (e: Event) => {
  const val = Number((e.target as HTMLInputElement).value) || 90
  control('turn_on', { brightness_pct: val, color_temp_kelvin: visual.value.colorTempK ?? 4000 })
}
const onColorTempChange = (e: Event) => {
  const val = Number((e.target as HTMLInputElement).value) || 4000
  control('turn_on', { brightness_pct: visual.value.brightnessPct ?? 90, color_temp_kelvin: val })
}
const onCoverChange = (e: Event) => {
  const val = Number((e.target as HTMLInputElement).value) || 0
  control('set_cover_position', { position: val })
}
const bumpTemp = (delta: number) => {
  const cur = Number(visual.value.targetTemp ?? 26)
  const next = Math.max(16, Math.min(30, Math.round(cur + delta)))
  control('set_temperature', { temperature: next })
}

// ===== 设备 3D 造型选择 =====
const chooseModel = (modelId: string) => {
  const item = selectedItem.value
  if (!item) return
  const itemId = String(item.id)
  const prefs = { ...modelPrefs.value, [itemId]: modelId }
  modelPrefs.value = prefs
  saveDeviceModelPrefs(storageKey.value, prefs)
  scene?.setDeviceModels(prefs)
  notify(`已切换为「${deviceModelLabel(selectedAdapter.value, modelId)}」造型`)
}

// ===== 场景预览（本地排程终态，不批量下发真实设备） =====
const previewScene = (sc: any) => {
  const actions = Array.isArray(sc?.actions) ? sc.actions : []
  if (!actions.length) {
    notify('该场景暂无可演示动作')
    return
  }
  const byId = new Map(localItems.value.map((it: any) => [String(it.id), it]))
  let applied = 0
  for (const act of actions) {
    const raw = act.entityId ? props.entityItemMap?.[act.entityId] : null
    if (raw === null || raw === undefined) continue
    const item = byId.get(String(raw))
    if (!item) continue
    const next = applyLocalControl(item, { service: act.service, data: act.data || {} })
    if (next) applied++
  }
  if (!applied) {
    notify('该场景点位不在当前楼层')
    return
  }
  scene?.applyStates(localItems.value)
  notify(`已预览场景「${sc.name}」`)
}

// ===== 视角工具 =====
const resetView = () => {
  scene?.resetView()
  clearSelection()
}
const toggleCutaway = () => {
  cutaway.value = !cutaway.value
  scene?.setCutaway(cutaway.value)
}

// ===== 对外能力：导出静态 PPT 时抓取当前 3D 画面 =====
const captureSnapshot = (): string | null => {
  if (!scene || !ready.value) return null
  return scene.captureSnapshot(1600, 900, 0.88)
}
const isReady = () => ready.value && !loading.value && !errorText.value

watch(
  () => props.items,
  (next) => {
    const nodeId = selectedNodeId.value
    localItems.value = cloneItems(next || [])
    scene?.applyStates(localItems.value)
    if (nodeId && nodeMap.value.has(nodeId)) scene?.setSelected(nodeId, false)
  }
)

onMounted(() => {
  startScene()
})

onBeforeUnmount(() => {
  disposed = true
  window.clearTimeout(toastTimer)
  scene?.dispose()
  scene = null
})

defineExpose({ captureSnapshot, isReady, selectItem, control, previewScene, chooseModel })
</script>

<style scoped>
.dts {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 320px;
  overflow: hidden;
  container-type: size;
  background: radial-gradient(120% 90% at 50% 8%, var(--color-palette-f2f6fb) 0%, var(--color-palette-dfe8f2) 46%, var(--color-palette-b9c7d8) 100%);
  color: var(--color-palette-14243a);
  font-family: 'PingFang SC', 'Microsoft YaHei', system-ui, sans-serif;
  user-select: none;
}
.dts.is-embed {
  border-radius: 0;
}
.dts__canvas {
  position: absolute;
  inset: 0;
  cursor: grab;
}
.dts__canvas:active {
  cursor: grabbing;
}
.dts__vignette {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background:
    linear-gradient(180deg, rgba(12, 24, 42, 0.34) 0%, rgba(12, 24, 42, 0) 20%),
    linear-gradient(0deg, rgba(12, 24, 42, 0.28) 0%, rgba(12, 24, 42, 0) 22%);
}

/* 顶部 */
.dts__top {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  pointer-events: none;
}
.dts__brand {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 999px;
  background: rgba(11, 23, 40, 0.62);
  border: 1px solid rgba(255, 255, 255, 0.16);
  color: var(--color-palette-ffffff);
  font-size: 12px;
  letter-spacing: 0.01em;
  backdrop-filter: blur(12px);
}
.dts__brand-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--color-palette-4ade80);
  box-shadow: 0 0 0 3px rgba(74, 222, 128, 0.22);
}
.dts__brand-name {
  font-weight: 600;
}
.dts__brand-sep {
  opacity: 0.5;
}
.dts__brand-floor {
  color: rgba(255, 255, 255, 0.86);
}
.dts__badges {
  display: flex;
  align-items: center;
  gap: 8px;
}
.dts__badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  color: var(--color-palette-e8f2ff);
  background: rgba(11, 23, 40, 0.62);
  border: 1px solid rgba(255, 255, 255, 0.16);
  backdrop-filter: blur(12px);
  white-space: nowrap;
}
.dts__badge.is-ha {
  color: var(--color-palette-d1fae5);
  border-color: rgba(74, 222, 128, 0.5);
  background: rgba(6, 78, 59, 0.66);
}
.dts__badge.is-demo {
  color: var(--color-palette-fef3c7);
  border-color: rgba(251, 191, 36, 0.45);
  background: rgba(120, 53, 15, 0.58);
}
.dts__badge--ghost {
  font-weight: 500;
  color: rgba(255, 255, 255, 0.88);
}

/* 加载 / 兜底 */
.dts__veil {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  background: rgba(14, 25, 42, 0.42);
  color: var(--color-palette-ffffff);
  font-size: 13px;
  backdrop-filter: blur(2px);
  z-index: 4;
}
.dts__veil--error {
  background: rgba(247, 250, 253, 0.94);
  color: var(--color-palette-334155);
}
.dts__veil--error strong {
  font-size: 15px;
  color: var(--color-palette-0f172a);
}
.dts__spinner {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: 2.5px solid rgba(255, 255, 255, 0.28);
  border-top-color: var(--color-palette-ffffff);
  animation: dts-spin 0.8s linear infinite;
}
@keyframes dts-spin {
  to {
    transform: rotate(360deg);
  }
}

/* 右侧面板 */
.dts__panel {
  position: absolute;
  top: 60px;
  right: 16px;
  bottom: 60px;
  width: 272px;
  display: flex;
  flex-direction: column;
  padding: 14px;
  border-radius: 16px;
  background: rgba(253, 254, 255, 0.9);
  border: 1px solid rgba(255, 255, 255, 0.7);
  box-shadow: 0 18px 40px rgba(15, 23, 42, 0.18), 0 2px 6px rgba(15, 23, 42, 0.08);
  backdrop-filter: blur(18px) saturate(1.2);
  overflow-y: auto;
  overscroll-behavior: contain;
  z-index: 3;
  scrollbar-width: thin;
  scrollbar-color: rgba(100, 116, 139, 0.35) transparent;
}
.dts__panel::-webkit-scrollbar {
  width: 5px;
}
.dts__panel::-webkit-scrollbar-thumb {
  background: rgba(100, 116, 139, 0.32);
  border-radius: 99px;
}
.dts__panel-head {
  display: flex;
  align-items: center;
  gap: 10px;
}
.dts__panel-avatar {
  width: 36px;
  height: 36px;
  border-radius: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--color-palette-64748b);
  background: var(--color-palette-eef2f7);
  flex: none;
  transition: all 0.2s ease;
}
.dts__panel-avatar.is-on {
  color: var(--color-palette-b45309);
  background: var(--color-palette-fff4d6);
  box-shadow: 0 0 0 3px rgba(251, 191, 36, 0.18);
}
.dts__panel-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.dts__panel-name {
  font-size: 13.5px;
  color: var(--color-palette-0f172a);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.dts__panel-room {
  font-size: 11px;
  color: var(--color-palette-64748b);
}
.dts__icon-btn {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  border: none;
  background: transparent;
  color: var(--color-palette-64748b);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.dts__icon-btn:hover {
  background: var(--color-palette-eef2f7);
  color: var(--color-palette-0f172a);
}
.dts__status-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 11px;
  padding: 7px 9px;
  border-radius: 10px;
  background: var(--color-palette-f1f5f9);
  font-size: 11.5px;
}
.dts__status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--color-palette-94a3b8);
}
.dts__status-dot.is-on {
  background: var(--color-palette-f59e0b);
  box-shadow: 0 0 0 3px rgba(245, 158, 11, 0.18);
}
.dts__status-text {
  flex: 1;
  min-width: 0;
  color: var(--color-palette-1e293b);
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.dts__source-tag {
  padding: 2px 6px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
  white-space: nowrap;
}
.dts__source-tag.is-ha {
  color: var(--color-palette-047857);
  background: var(--color-palette-d1fae5);
}
.dts__source-tag.is-local {
  color: var(--color-palette-475569);
  background: var(--color-palette-e2e8f0);
}

/* 控制区 */
.dts__controls {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
}
.dts__power {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 36px;
  border-radius: 11px;
  border: 1px solid var(--color-palette-cbd5e1);
  background: var(--color-palette-ffffff);
  color: var(--color-palette-334155);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.18s ease;
}
.dts__power:hover {
  border-color: var(--color-palette-94a3b8);
}
.dts__power.is-on {
  color: var(--color-palette-92400e);
  border-color: var(--color-palette-fcd34d);
  background: linear-gradient(180deg, var(--color-palette-fffbeb), var(--color-palette-fef3c7));
  box-shadow: 0 4px 12px rgba(245, 158, 11, 0.18);
}
.dts__field {
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.dts__field-label {
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  font-size: 11px;
  color: var(--color-palette-64748b);
}
.dts__field-label em {
  font-style: normal;
  font-weight: 600;
  color: var(--color-palette-1e293b);
}
.dts__field input[type='range'] {
  width: 100%;
  height: 4px;
  accent-color: var(--color-palette-1677ff);
  cursor: pointer;
}
.dts__field input[type='range']:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.dts__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}
.dts__chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 9px;
  border-radius: 999px;
  border: 1px solid var(--color-palette-dbe3ec);
  background: var(--color-palette-ffffff);
  color: var(--color-palette-475569);
  font-size: 11px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.dts__chip:hover:not(:disabled) {
  border-color: var(--color-palette-93c5fd);
  color: var(--color-palette-1d4ed8);
}
.dts__chip.is-active {
  color: var(--color-palette-ffffff);
  background: var(--color-palette-1677ff);
  border-color: var(--color-palette-1677ff);
  font-weight: 600;
}
.dts__chip:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.dts__swatch {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  border: 1px solid rgba(15, 23, 42, 0.18);
}
.dts__seg {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 4px;
  padding: 3px;
  border-radius: 10px;
  background: var(--color-palette-eef2f7);
}
.dts__seg-btn {
  height: 28px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--color-palette-475569);
  font-size: 11.5px;
  font-weight: 500;
  cursor: pointer;
}
.dts__seg-btn.is-active {
  background: var(--color-palette-ffffff);
  color: var(--color-palette-0f172a);
  font-weight: 600;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.12);
}
.dts__climate-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 10px;
  border-radius: 12px;
  background: var(--color-palette-f1f5f9);
}
.dts__round-btn {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  border: 1px solid var(--color-palette-cbd5e1);
  background: var(--color-palette-ffffff);
  color: var(--color-palette-334155);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.dts__round-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.dts__temp {
  display: flex;
  flex-direction: column;
  align-items: center;
  line-height: 1.15;
}
.dts__temp strong {
  font-size: 20px;
  color: var(--color-palette-0f172a);
  font-variant-numeric: tabular-nums;
}
.dts__temp span {
  font-size: 10px;
  color: var(--color-palette-64748b);
}
.dts__readonly {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 12px;
  padding: 8px 10px;
  border-radius: 10px;
  background: var(--color-palette-f1f5f9);
  color: var(--color-palette-64748b);
  font-size: 11.5px;
}
.dts__models {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--color-palette-dbe3ec);
  display: flex;
  flex-direction: column;
  gap: 7px;
}
.dts__models .dts__field-label {
  justify-content: flex-start;
}

/* 未选中：概览 + 设备列表 */
.dts__overview {
  display: flex;
  flex-direction: column;
  gap: 9px;
}
.dts__overview-title {
  margin: 0;
  font-size: 14px;
  line-height: 1.4;
  color: var(--color-palette-0f172a);
}
.dts__overview-desc {
  margin: 0;
  font-size: 11.5px;
  line-height: 1.65;
  color: var(--color-palette-64748b);
}
.dts__overview-stats {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.dts__overview-stats span {
  padding: 4px 8px;
  border-radius: 8px;
  background: var(--color-palette-f1f5f9);
  color: var(--color-palette-64748b);
  font-size: 10.5px;
}
.dts__overview-stats strong {
  color: var(--color-palette-0f172a);
}
.dts__device-list {
  display: flex;
  flex-direction: column;
  gap: 3px;
  margin-top: 2px;
}
.dts__device-row {
  display: flex;
  align-items: center;
  gap: 7px;
  width: 100%;
  padding: 6px 7px;
  border: none;
  border-radius: 9px;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s ease;
}
.dts__device-row:hover {
  background: var(--color-palette-eef4fb);
}
.dts__device-icon {
  width: 24px;
  height: 24px;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--color-palette-eef2f7);
  color: var(--color-palette-64748b);
  flex: none;
}
.dts__device-icon.is-on {
  background: var(--color-palette-fff4d6);
  color: var(--color-palette-b45309);
}
.dts__device-name {
  flex: 1;
  min-width: 0;
  font-size: 11.5px;
  color: var(--color-palette-1e293b);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.dts__device-room {
  font-size: 10px;
  color: var(--color-palette-94a3b8);
  white-space: nowrap;
}
.dts__device-state {
  font-size: 10px;
  color: var(--color-palette-94a3b8);
  white-space: nowrap;
  min-width: 26px;
  text-align: right;
}
.dts__device-state.is-on {
  color: var(--color-palette-b45309);
  font-weight: 600;
}

/* 底部场景与工具 */
.dts__bottom {
  position: absolute;
  left: 16px;
  right: 16px;
  bottom: 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  pointer-events: none;
  z-index: 3;
}
.dts__scenes {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  pointer-events: auto;
}
.dts__scenes-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 9px;
  border-radius: 999px;
  background: rgba(11, 23, 40, 0.6);
  color: rgba(255, 255, 255, 0.9);
  font-size: 11px;
  backdrop-filter: blur(10px);
}
.dts__scene-btn {
  padding: 5px 11px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  background: rgba(255, 255, 255, 0.88);
  color: var(--color-palette-1e293b);
  font-size: 11.5px;
  font-weight: 500;
  cursor: pointer;
  backdrop-filter: blur(10px);
  transition: all 0.16s ease;
}
.dts__scene-btn:hover:not(:disabled) {
  background: var(--color-palette-ffffff);
  transform: translateY(-1px);
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.18);
}
.dts__scene-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.dts__tools {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
  pointer-events: auto;
}
.dts__tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 10px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  background: rgba(11, 23, 40, 0.62);
  color: var(--color-palette-f8fafc);
  font-size: 11px;
  cursor: pointer;
  backdrop-filter: blur(10px);
  transition: all 0.16s ease;
}
.dts__tool-btn:hover {
  background: rgba(15, 28, 48, 0.82);
}
.dts__tool-btn.is-active {
  color: var(--color-palette-0b1728);
  background: rgba(255, 255, 255, 0.92);
  border-color: transparent;
  font-weight: 600;
}
.dts__btn {
  padding: 7px 14px;
  border-radius: 10px;
  border: 1px solid var(--color-palette-cbd5e1);
  background: var(--color-palette-ffffff);
  color: var(--color-palette-334155);
  font-size: 12px;
  cursor: pointer;
}
.dts__btn--primary {
  border-color: var(--color-palette-1677ff);
  background: var(--color-palette-1677ff);
  color: var(--color-palette-ffffff);
}
.dts__toast {
  position: absolute;
  left: 50%;
  bottom: 64px;
  transform: translateX(-50%);
  padding: 8px 16px;
  border-radius: 999px;
  background: rgba(15, 23, 42, 0.88);
  color: var(--color-palette-ffffff);
  font-size: 12px;
  white-space: nowrap;
  z-index: 6;
  box-shadow: 0 10px 24px rgba(15, 23, 42, 0.25);
}
.dts-fade-enter-active,
.dts-fade-leave-active {
  transition: opacity 0.2s ease;
}
.dts-fade-enter-from,
.dts-fade-leave-to {
  opacity: 0;
}

/* 窄容器（如手机直接嵌入 viewer embed=twin）：面板改底部抽屉 */
@container (max-width: 760px) {
  .dts__top {
    padding: 8px 10px;
  }
  .dts__brand {
    font-size: 10.5px;
    padding: 5px 9px;
    max-width: 62%;
    overflow: hidden;
  }
  .dts__brand-floor {
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .dts__badge--ghost {
    display: none;
  }
  .dts__badge {
    font-size: 10px;
    padding: 4px 8px;
  }
  .dts__panel {
    top: auto;
    left: 8px;
    right: 8px;
    bottom: 52px;
    width: auto;
    max-height: 42%;
    padding: 11px;
    border-radius: 14px;
  }
  .dts__overview-desc {
    display: none;
  }
  .dts__device-list {
    max-height: 92px;
    overflow-y: auto;
  }
  .dts__bottom {
    left: 8px;
    right: 8px;
    bottom: 8px;
  }
  .dts__scenes-label {
    display: none;
  }
  .dts__scenes {
    max-width: 56%;
    flex-wrap: nowrap;
    overflow-x: auto;
    scrollbar-width: none;
  }
  .dts__scenes::-webkit-scrollbar {
    display: none;
  }
  .dts__scene-btn {
    white-space: nowrap;
    font-size: 10.5px;
    padding: 4px 9px;
  }
  .dts__tool-btn span {
    display: none;
  }
  .dts__tool-btn {
    padding: 6px;
  }
  .dts__toast {
    bottom: 56px;
    font-size: 11px;
    max-width: 86%;
    white-space: normal;
    text-align: center;
  }
}
</style>