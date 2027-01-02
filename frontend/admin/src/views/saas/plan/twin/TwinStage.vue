<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div ref="rootRef" class="twin" :class="{ 'is-walk': walkMode, 'is-minimal': minimal }">
    <div ref="canvasHost" class="twin__canvas"></div>

    <!-- ===== 顶部：品牌胶囊 / 模块胶囊 / 工具 ===== -->
    <header class="twin-top">
      <div class="twin-brand">
        <span class="twin-brand__logo"><Icon icon="mdi:home-city-outline" :size="18" /></span>
        <div class="twin-brand__text">
          <b>{{ activePlanName || '方案' }}</b>
          <small>{{ floorName }} · 数字孪生</small>
        </div>
        <span class="twin-chip" :class="`is-${dataSource.key}`" :title="`数据来源：${dataSource.label}`">
          <i class="twin-chip__dot"></i>{{ dataSource.label }}
        </span>
      </div>

      <nav class="twin-modules" role="tablist" aria-label="功能模块">
        <button
          v-for="m in MODULES"
          :key="m.id"
          type="button"
          role="tab"
          class="twin-modules__btn"
          :class="{ 'is-active': activeModule === m.id && !activeSubsystem }"
          :aria-selected="activeModule === m.id && !activeSubsystem"
          @click="pickModule(m.id)"
        >
          <Icon :icon="m.icon" :size="15" />
          <span>{{ m.label }}</span>
        </button>
      </nav>

      <div class="twin-tools" role="toolbar" aria-label="场景工具">
        <button type="button" class="twin-tool" title="搜索房间 / 设备 (Ctrl+K)" aria-label="搜索" @click="openSearch">
          <Icon icon="mdi:magnify" :size="17" /><span>搜索</span>
        </button>
        <button
          type="button"
          class="twin-tool"
          :class="{ 'is-active': walkMode }"
          :title="walkMode ? '退出漫游 (Esc)' : '第一人称漫游'"
          :aria-pressed="walkMode"
          @click="toggleWalk"
        >
          <Icon icon="mdi:walk" :size="17" /><span>{{ walkMode ? '退出' : '漫游' }}</span>
        </button>
        <button
          type="button"
          class="twin-tool"
          :class="{ 'is-active': !cutaway && cutawaySupported }"
          :disabled="!cutawaySupported"
          :title="cutawaySupported ? (cutaway ? '切换到完整墙高' : '切换到剖切视图') : 'GLB 模型不支持剖切'"
          @click="toggleCutaway"
        >
          <Icon icon="mdi:layers-outline" :size="17" /><span>剖切</span>
        </button>
        <el-slider
          v-if="cutawaySupported"
          data-testid="twin-cut-height"
          v-model="cutHeightM"
          class="twin-cut-slider"
          :min="0.4"
          :max="2.6"
          :step="0.01"
          :disabled="!cutaway"
          title="剖切高度（米）"
          @change="onCutHeightChange"
        />
        <button type="button" class="twin-tool" :class="{ 'is-active': sceneOpen }" title="场景风格与内置办公示例" @click="sceneOpen = true">
          <Icon icon="mdi:office-building-outline" :size="17" /><span>场景</span>
        </button>
        <button type="button" class="twin-tool" title="打开模型导入 / 导出" @click="openModel">
          <Icon icon="mdi:cube-outline" :size="17" /><span>模型</span>
        </button>
        <button type="button" class="twin-tool" title="复位视角" @click="resetView">
          <Icon icon="mdi:crosshairs-gps" :size="17" /><span>复位</span>
        </button>
      </div>
    </header>

    <!-- ===== 左侧 12 类子系统栏 ===== -->
    <nav class="twin-rail" aria-label="子系统">
      <button
        v-for="s in SUBSYSTEMS"
        :key="s.id"
        type="button"
        class="twin-rail__btn"
        :class="{ 'is-active': activeSubsystem === s.id || (s.id === 'floor' && !activeSubsystem && activeModule === 'devices') }"
        :aria-pressed="activeSubsystem === s.id"
        :title="`${s.label}${s.id !== 'floor' && subsystemCounts[s.id] ? `（${subsystemCounts[s.id]}）` : ''}`"
        @click="pickSubsystem(s.id)"
      >
        <span class="twin-rail__ico"><Icon :icon="s.icon" :size="20" /></span>
        <span class="twin-rail__label">{{ s.label.replace('系统', '').replace('报警', '') }}</span>
        <i v-if="s.id !== 'floor' && subsystemCounts[s.id]" class="twin-rail__count">{{ subsystemCounts[s.id] }}</i>
      </button>
    </nav>

    <!-- ===== 子系统下的点位清单 ===== -->
    <section v-if="activeSubsystem && activeSubsystem !== 'floor'" class="twin-list" aria-label="点位列表">
      <header class="twin-list__head">
        <Icon :icon="SUBSYSTEM_ICON[activeSubsystem] || 'mdi:shape-outline'" :size="16" />
        <b>{{ SUBSYSTEM_LABEL[activeSubsystem] }}</b>
        <span class="twin-list__count">{{ listItems.length }}</span>
        <button type="button" class="tw-close-btn" aria-label="关闭列表" @click="clearFilter()">
          <Icon icon="mdi:close" :size="15" />
        </button>
      </header>
      <div v-if="listItems.length" class="twin-list__body">
        <button
          v-for="it in listItems"
          :key="it.node.id"
          type="button"
          class="twin-list__item"
          :class="{ 'is-active': selectedNodeId === it.node.id }"
          @click="selectFromList(it.node.id)"
        >
          <span class="twin-list__ico" :class="{ 'is-on': it.on }">
            <Icon :icon="it.icon" :size="16" />
          </span>
          <span class="twin-list__text">
            <b>{{ it.node.name }}</b>
            <small>{{ it.roomName }} · {{ it.stateText }}</small>
          </span>
          <Icon icon="mdi:chevron-right" :size="16" class="twin-list__arrow" />
        </button>
      </div>
      <div v-else class="twin-list__empty">当前方案没有该类设备</div>
    </section>

    <!-- ===== 右侧：楼层卡 + 设备 Inspector ===== -->
    <div class="twin-right">
      <section v-if="floorCards.length > 1 && !walkMode" class="twin-floors" aria-label="楼层切换">
        <header class="twin-floors__head">
          <Icon icon="mdi:layers-triple-outline" :size="14" />
          <span>楼层</span>
        </header>
        <button
          v-for="f in floorCards"
          :key="String(f.id)"
          type="button"
          class="twin-floors__row"
          :class="{ 'is-active': f.active }"
          @click="onFloorPick(f.id)"
        >
          <svg class="twin-floors__thumb" viewBox="0 0 100 70" aria-hidden="true">
            <rect x="4" y="4" width="92" height="62" rx="8" fill="rgba(148,163,184,0.12)" />
            <polygon v-for="(pts, i) in f.polys" :key="i" :points="pts" fill="rgba(47,124,246,0.28)" stroke="rgba(47,124,246,0.75)" stroke-width="2" />
          </svg>
          <span class="twin-floors__name">{{ f.name }}</span>
          <Icon v-if="f.active" icon="mdi:check-circle" :size="15" />
        </button>
      </section>

      <TwinInspector
        v-if="selectedItem && !walkMode"
        :item="selectedItem"
        :adapter="selectedAdapter"
        :floor-name="floorName"
        :room-name="selectedRoomName"
        :pager="pagerState"
        :send="sendControl"
        @close="selectNode(null)"
        @prev="stepPeer(-1)"
        @next="stepPeer(1)"
      />
    </div>

    <!-- ===== 漫游：触屏方向盘 ===== -->
    <div v-if="walkMode" class="twin-dpad" aria-label="漫游方向控制">
      <button
        type="button"
        class="twin-dpad__btn twin-dpad__btn--up"
        aria-label="前进"
        @pointerdown.prevent="setWalkDir('forward', true)"
        @pointerup.prevent="setWalkDir('forward', false)"
        @pointerleave="setWalkDir('forward', false)"
        @pointercancel="setWalkDir('forward', false)"
      >
        <Icon icon="mdi:chevron-up" :size="24" />
      </button>
      <button
        type="button"
        class="twin-dpad__btn twin-dpad__btn--left"
        aria-label="左移"
        @pointerdown.prevent="setWalkDir('left', true)"
        @pointerup.prevent="setWalkDir('left', false)"
        @pointerleave="setWalkDir('left', false)"
        @pointercancel="setWalkDir('left', false)"
      >
        <Icon icon="mdi:chevron-left" :size="24" />
      </button>
      <button
        type="button"
        class="twin-dpad__btn twin-dpad__btn--down"
        aria-label="后退"
        @pointerdown.prevent="setWalkDir('back', true)"
        @pointerup.prevent="setWalkDir('back', false)"
        @pointerleave="setWalkDir('back', false)"
        @pointercancel="setWalkDir('back', false)"
      >
        <Icon icon="mdi:chevron-down" :size="24" />
      </button>
      <button
        type="button"
        class="twin-dpad__btn twin-dpad__btn--right"
        aria-label="右移"
        @pointerdown.prevent="setWalkDir('right', true)"
        @pointerup.prevent="setWalkDir('right', false)"
        @pointerleave="setWalkDir('right', false)"
        @pointercancel="setWalkDir('right', false)"
      >
        <Icon icon="mdi:chevron-right" :size="24" />
      </button>
    </div>

    <!-- ===== 底部提示 ===== -->
    <div class="twin-hint" aria-hidden="true">
      <template v-if="walkMode">拖动环视 · WASD / 方向键移动 · Shift 加速 · Esc 退出漫游</template>
      <template v-else>拖动旋转 · 滚轮缩放 · 右键平移 · 双击空白复位 · 点击设备查看详情</template>
    </div>

    <!-- ===== 悬停提示 ===== -->
    <div v-if="hover && !walkMode" class="twin-hover" :style="{ left: hover.x + 'px', top: hover.y + 'px' }">
      {{ hoverText }}
    </div>

    <!-- ===== 搜索面板 ===== -->
    <div v-if="searchOpen" class="twin-modal" @click.self="searchOpen = false">
      <div class="twin-search" role="dialog" aria-label="搜索房间或设备">
        <div class="twin-search__bar">
          <Icon icon="mdi:magnify" :size="18" />
          <input
            ref="searchInput"
            v-model="searchQuery"
            type="text"
            placeholder="搜索房间 / 设备名称…"
            aria-label="搜索房间或设备"
            @keydown="onSearchKey"
          />
          <kbd>Esc</kbd>
        </div>
        <div class="twin-search__list">
          <button
            v-for="(r, idx) in searchResults"
            :key="r.key"
            type="button"
            class="twin-search__row"
            :class="{ 'is-active': idx === searchIndex }"
            @mouseenter="searchIndex = idx"
            @click="selectSearchResult(r)"
          >
            <span class="twin-search__ico"><Icon :icon="r.icon" :size="16" /></span>
            <span class="twin-search__text">
              <b>{{ r.name }}</b>
              <small>{{ r.sub }}</small>
            </span>
            <span v-if="r.type === 'room'" class="twin-search__tag">房间</span>
          </button>
          <div v-if="!searchResults.length" class="twin-search__empty">没有匹配的房间或设备</div>
        </div>
      </div>
    </div>

    <!-- ===== 场景风格 / 内置办公演示 ===== -->
    <div v-if="sceneOpen" class="twin-modal" @click.self="sceneOpen = false">
      <div class="twin-model twin-scene" role="dialog" aria-label="场景风格与办公示例">
        <header class="twin-model__head">
          <div>
            <b>场景风格与示例</b>
            <small>当前：{{ effectiveStyleLabel }}风 · {{ demoMode ? '内置办公演示（本地模拟）' : '当前方案' }}</small>
          </div>
          <button type="button" class="tw-close-btn" aria-label="关闭" @click="sceneOpen = false">
            <Icon icon="mdi:close" :size="16" />
          </button>
        </header>

        <div class="twin-model__grid">
          <section class="twin-model__card">
            <h4><Icon icon="mdi:palette-swatch-outline" :size="15" /> 场景风格</h4>
            <p>家居风：自动布置家具家电与木地板；办公风：启用 CC0 办公家具、地毯地面、顶部中央空调风管/水管/桥架/线性灯带及机房机柜。</p>
            <div class="twin-seg" role="group" aria-label="场景风格">
              <button type="button" class="twin-seg__btn" :class="{ 'is-active': styleSel === 'auto' }" @click="applyLookLook('auto')">
                自动识别
              </button>
              <button type="button" class="twin-seg__btn" :class="{ 'is-active': styleSel === 'home' }" @click="applyLookLook('home')">
                家居风
              </button>
              <button type="button" class="twin-seg__btn" :class="{ 'is-active': styleSel === 'office' }" @click="applyLookLook('office')">
                办公风
              </button>
            </div>
            <p class="twin-model__tip">
              自动识别结果：<b>{{ styleAutoDetected === 'office' ? '办公风' : '家居风' }}</b>
              <template v-if="styleSel === 'auto'">（已生效）</template>
            </p>
            <p class="twin-model__note">{{ kitSummary }}</p>
          </section>

          <section class="twin-model__card">
            <h4><Icon icon="mdi:office-building-outline" :size="15" /> 内置办公示例</h4>
            <p>两层总部办公场景（约 540㎡ + 360㎡）：机房机柜、开放工位、大/小会议室、经理室、前台、茶水间、休闲区与顶部机电。全部本地模拟，不发任何后端请求；点击设备即可体验本地控制预演。</p>
            <div class="twin-model__row">
              <button v-if="!demoMode" type="button" class="tw-primary-btn" :disabled="loading" @click="enterDemo">
                打开办公总部示例
              </button>
              <button v-else type="button" class="tw-ghost-btn" @click="exitDemo">返回当前方案</button>
            </div>
            <p v-if="demoMode" class="twin-model__tip">演示中：可在右侧楼层卡切换 1F / 2F。</p>
          </section>
        </div>

        <section class="twin-model__diag">
          <h4><Icon icon="mdi:information-outline" :size="15" /> 当前场景</h4>
          <div class="twin-model__stats">
            <span>风格 <b>{{ effectiveStyleLabel }}</b></span>
            <span>顶部机电 <b>{{ stats.hasCeiling ? '已启用' : '未启用' }}</b></span>
            <span>Draw calls <b>{{ stats.calls }}</b></span>
            <span>三角形 <b>{{ stats.triangles.toLocaleString() }}</b></span>
            <span>设备 <b>{{ stats.devices }}</b></span>
            <span>几何体 <b>{{ stats.geometries }}</b></span>
          </div>
        </section>
      </div>
    </div>

    <!-- ===== 模型导入 / 导出 / 诊断 ===== -->
    <div v-if="modelOpen" class="twin-modal" @click.self="modelOpen = false">
      <div class="twin-model" role="dialog" aria-label="3D 模型与诊断">
        <header class="twin-model__head">
          <div>
            <b>3D 模型与诊断</b>
            <small>GLB + TwinManifest 0.2.0 往返 · 当前来源：{{ modelSource === 'glb' ? `GLB 模型（${importedName}）` : '方案自动生成' }}</small>
          </div>
          <button type="button" class="tw-close-btn" aria-label="关闭" @click="modelOpen = false">
            <Icon icon="mdi:close" :size="16" />
          </button>
        </header>

        <div class="twin-model__grid">
          <section class="twin-model__card">
            <h4><Icon icon="mdi:download" :size="15" /> 导出当前户型</h4>
            <p>把当前方案导出为 <code>scene.glb</code> + <code>twin.json</code>，可在 Blender 等工具中二次编辑，或作为外部模型再导入。</p>
            <button type="button" class="tw-primary-btn" :disabled="exporting || modelSource === 'glb'" @click="doExport">
              {{ exporting ? '导出中…' : '导出 GLB + twin.json' }}
            </button>
            <p v-if="modelSource === 'glb'" class="twin-model__tip">当前正在浏览导入的 GLB，恢复自动户型后可导出。</p>
            <p v-if="exportNote" class="twin-model__note">{{ exportNote }}</p>
          </section>

          <section class="twin-model__card">
            <h4><Icon icon="mdi:upload" :size="15" /> 导入外部模型</h4>
            <p>选择配套的 <code>twin.json</code> 与 <code>scene.glb</code>。GLB 内节点名需与 manifest 的 <code>mesh_node</code> 对应。</p>
            <label class="twin-file">
              <span>{{ manifestFile ? manifestFile.name : '选择 twin.json' }}</span>
              <input type="file" accept=".json,application/json" @change="onManifestPick" />
            </label>
            <label class="twin-file">
              <span>{{ glbFile ? glbFile.name : '选择 scene.glb' }}</span>
              <input type="file" accept=".glb,model/gltf-binary" @change="onGlbPick" />
            </label>
            <div class="twin-model__row">
              <button type="button" class="tw-primary-btn" :disabled="importing || !manifestFile || !glbFile" @click="doImport">
                {{ importing ? '载入中…' : '载入模型' }}
              </button>
              <button v-if="modelSource === 'glb'" type="button" class="tw-ghost-btn" @click="restoreAuto">恢复自动户型</button>
            </div>
            <p v-if="importNote" class="twin-model__note">{{ importNote }}</p>
          </section>
        </div>

        <section class="twin-model__diag">
          <h4><Icon icon="mdi:information-outline" :size="15" /> 渲染诊断</h4>
          <div class="twin-model__stats">
            <span>Draw calls <b>{{ stats.calls }}</b></span>
            <span>三角形 <b>{{ stats.triangles.toLocaleString() }}</b></span>
            <span>设备 <b>{{ stats.devices }}</b></span>
            <span>房间 <b>{{ stats.rooms }}</b></span>
            <span>几何体 <b>{{ stats.geometries }}</b></span>
            <span>纹理 <b>{{ stats.textures }}</b></span>
            <span>渲染模式 <b>{{ stats.mode === 'glb' ? 'GLB 模型' : '程序化户型' }}</b></span>
          </div>
          <div class="twin-model__row">
            <label class="twin-model__label" for="twin-quality">渲染质量</label>
            <select id="twin-quality" v-model="qualityLocal" class="twin-select" @change="onQualityChange">
              <option value="high">高（DPR ≤ 2，2048 阴影）</option>
              <option value="medium">均衡（DPR ≤ 1.5，1024 阴影）</option>
              <option value="low">低（DPR ≤ 1.15，关闭阴影）</option>
            </select>
            <button type="button" class="tw-ghost-btn" @click="refreshStats">刷新</button>
          </div>
          <ul v-if="importDiagnostics.length" class="twin-model__diags">
            <li v-for="(d, i) in importDiagnostics.slice(0, 14)" :key="i" :class="`is-${d.level}`">
              <b>{{ d.level.toUpperCase() }}</b>
              <code>{{ d.path }}</code>
              <span>{{ d.message }}</span>
            </li>
          </ul>
        </section>
      </div>
    </div>

    <!-- ===== 加载 / 错误遮罩 ===== -->
    <div v-if="loading" class="twin-overlay">
      <span class="twin-spinner"></span>
      <p>正在装配 3D 户型…</p>
    </div>
    <div v-else-if="errorText" class="twin-overlay twin-overlay--error" role="alert">
      <Icon icon="mdi:cube-off-outline" :size="34" />
      <p class="twin-overlay__title">3D 数字孪生加载失败</p>
      <p class="twin-overlay__desc">{{ errorText }}</p>
      <button type="button" class="tw-primary-btn" @click="retryInit">重试</button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Icon } from '@iconify/vue'
import TwinInspector from './TwinInspector.vue'
import { buildTwinManifest, roomPolygonPx, slugify } from './manifest'
import {
  SUBSYSTEMS,
  SUBSYSTEM_ICON,
  SUBSYSTEM_LABEL,
  DOMAIN_ICON,
  classifyItem,
  sourceLabel
} from './subsystem'
import { validateTwinManifest } from './validate'
import { TwinScene, type TwinPlanInput } from './scene'
import { loadThreeKit } from './three'
import type { TwinDiagnostic, TwinManifest } from './types'
import { applyLocalControl } from '../viewer/scenePlayer'
import { detectPlanStyle } from './autoLayout'
import { loadOfficeKit, officeKitSummary, type OfficeKit } from './officeKit'
import { buildOfficeDemo, type OfficeDemoPlan } from './officeDemo'

const props = defineProps<{
  planName?: string
  floorplan: any
  rooms: any[]
  items: any[]
  walls: any[]
  floors?: Array<{ id: any; name?: string; floorIndex?: number; rooms?: any[] }>
  activeFloorId?: any
  quality?: 'low' | 'medium' | 'high'
  shareMode?: boolean
  /** 嵌入模式（HTML PPT / 演示册 iframe）：仅保留 3D 画布与拖拽交互，隐藏完整 Viewer 控件 */
  minimal?: boolean
  controlRequest?: (
    item: any,
    payload: { service: string; data?: Record<string, any> }
  ) => Promise<{ ok: boolean; message?: string }> | void
}>()

const emit = defineEmits<{ fallback: [reason: string]; floorChange: [id: any] }>()

const MODULES = [
  { id: 'devices', label: '设备', icon: 'mdi:home-outline', systems: null as string[] | null },
  { id: 'environment', label: '环境', icon: 'mdi:leaf', systems: ['hvac', 'door_window'] },
  { id: 'energy', label: '能源', icon: 'mdi:lightning-bolt', systems: ['lighting', 'control_panel', 'curtain', 'water_valve'] },
  { id: 'security', label: '安防', icon: 'mdi:shield-home', systems: ['camera', 'access', 'smoke', 'water_leak', 'network'] }
]

const rootRef = ref<HTMLElement | null>(null)
const canvasHost = ref<HTMLElement | null>(null)
const loading = ref(true)
const errorText = ref('')
const walkMode = ref(false)
const cutaway = ref(true)
const cutawaySupported = ref(true)
/** 剖切高度（米）：0.40–2.60，默认 1.22 */
const cutHeightM = ref(1.22)
const activeModule = ref('devices')
const activeSubsystem = ref<string | null>(null)
const selectedNodeId = ref<string | null>(null)
const hover = ref<{ nodeId: string; x: number; y: number } | null>(null)
const searchOpen = ref(false)
const searchQuery = ref('')
const searchIndex = ref(0)
const searchInput = ref<HTMLInputElement | null>(null)
const modelOpen = ref(false)
const modelSource = ref<'procedural' | 'glb'>('procedural')
const importedName = ref('')
const importDiagnostics = ref<TwinDiagnostic[]>([])
const importNote = ref('')
const exportNote = ref('')
const exporting = ref(false)
const importing = ref(false)
const manifestFile = ref<File | null>(null)
const glbFile = ref<File | null>(null)
const qualityLocal = ref<'low' | 'medium' | 'high'>(props.quality || 'high')
const stats = ref({
  calls: 0,
  triangles: 0,
  geometries: 0,
  textures: 0,
  mode: 'procedural',
  camera: 'orbit',
  devices: 0,
  rooms: 0,
  style: null as string | null,
  hasCeiling: false
})
// 场景风格 / 办公套件 / 内置演示
const sceneOpen = ref(false)
const styleSel = ref<'auto' | 'home' | 'office'>('auto')
const styleBeforeDemo = ref<'auto' | 'home' | 'office'>('auto')
const officeKit = ref<OfficeKit | null>(null)
const kitLoading = ref(false)
const kitError = ref('')
const demoMode = ref(false)
const demoPlanData = ref<OfficeDemoPlan | null>(null)
const demoFloorIdx = ref(0)

const reducedMotion =
  typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia('(prefers-reduced-motion: reduce)').matches
    : false

// ===== 当前激活数据（演示模式或方案 props） =====
const activeFloor = computed(() => {
  const d = demoPlanData.value
  if (demoMode.value && d) return d.floors[demoFloorIdx.value] || d.floors[0]
  return null
})
const activeFloorplan = computed(() => activeFloor.value?.floorplan || props.floorplan)
const activeRooms = computed(() => activeFloor.value?.rooms || props.rooms || [])
const activeItems = computed(() => activeFloor.value?.items || props.items || [])
const activeWalls = computed(() => activeFloor.value?.walls || props.walls || [])
const activePlanName = computed(() => (demoMode.value && demoPlanData.value ? demoPlanData.value.planName : props.planName))
const activeFloors = computed(() =>
  demoMode.value && demoPlanData.value
    ? demoPlanData.value.floors.map((f) => ({ id: f.id, name: f.name, floorIndex: f.floorIndex, rooms: f.rooms }))
    : props.floors || []
)
const activeFloorId = computed(() =>
  demoMode.value && demoPlanData.value ? demoPlanData.value.floors[demoFloorIdx.value]?.id : props.activeFloorId
)
const styleAutoDetected = computed<'home' | 'office'>(() =>
  detectPlanStyle({
    planName: activePlanName.value || '',
    rooms: activeRooms.value,
    items: activeItems.value
  })
)
const effectiveStyle = computed<'home' | 'office' | undefined>(() =>
  styleSel.value === 'auto' ? undefined : styleSel.value
)
const needOfficeKit = computed(() => (styleSel.value === 'auto' ? styleAutoDetected.value : styleSel.value) === 'office')
const effectiveStyleLabel = computed(() => {
  const st = effectiveStyle.value || styleAutoDetected.value
  return st === 'office' ? '办公' : '家居'
})
const kitSummary = computed(() => {
  if (kitLoading.value) return '正在加载办公家具套件…'
  if (kitError.value) return `套件加载失败：${kitError.value}（已降级为程序化家具）`
  if (officeKit.value) {
    const sm = officeKitSummary(officeKit.value)
    return `办公家具套件：${sm.models} 个 CC0 模型 · ${(sm.bytes / 1024 / 1024).toFixed(2)} MB · ${sm.triangles.toLocaleString()} 三角`
  }
  return '办公家具套件按需加载（仅办公风请求静态模型）'
})

// ===== 方案 → Manifest / 场景输入 =====
const built = computed(() =>
  buildTwinManifest({
    planId: activeFloorplan.value?.planId ?? activeFloorplan.value?.id ?? 'local',
    planName: activePlanName.value,
    floorplan: activeFloorplan.value,
    rooms: activeRooms.value,
    items: activeItems.value,
    walls: activeWalls.value
  })
)
const manifest = computed<TwinManifest>(() => built.value.manifest)
const planInput = computed<TwinPlanInput | null>(() =>
  activeFloorplan.value
    ? {
        floorplan: activeFloorplan.value,
        rooms: activeRooms.value,
        items: activeItems.value,
        walls: activeWalls.value,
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
const systems = computed<Record<string, string>>(() => {
  const out: Record<string, string> = {}
  const itemById = new Map((activeItems.value || []).map((it) => [String(it.id), it]))
  for (const n of manifest.value.nodes) {
    if (n.kind === 'room') continue
    const b = bindingByNode.value.get(n.id)
    const itemId = b?.options?.item_id
    const item = itemId ? itemById.get(String(itemId)) : null
    out[n.id] = classifyItem(item, b?.adapter)
  }
  return out
})
const roomNameById = computed(() => new Map((manifest.value.rooms || []).map((r) => [r.id, r.name])))
const floorName = computed(() => activeFloorplan.value?.name || '当前楼层')

const nodeSubsystem = (nodeId: string) => systems.value[nodeId] || 'control_panel'
const nodeRoomName = (nodeId: string) => {
  const n = nodeMap.value.get(nodeId)
  return (n?.room_id && roomNameById.value.get(n.room_id)) || '未归属房间'
}
const deviceNodes = computed(() => manifest.value.nodes.filter((n) => n.kind !== 'room'))

const subsystemCounts = computed(() => {
  const out: Record<string, number> = {}
  for (const n of deviceNodes.value) {
    const s = nodeSubsystem(n.id)
    out[s] = (out[s] || 0) + 1
  }
  return out
})

const selectedItem = computed(() => {
  if (!selectedNodeId.value) return null
  const itemId = itemByNode.value.get(selectedNodeId.value)
  if (!itemId) return null
  return (activeItems.value || []).find((it) => String(it.id) === itemId) || null
})
const selectedAdapter = computed(() => {
  if (!selectedNodeId.value) return 'switch'
  return bindingByNode.value.get(selectedNodeId.value)?.adapter || 'switch'
})
const selectedRoomName = computed(() => (selectedNodeId.value ? nodeRoomName(selectedNodeId.value) : ''))

const peers = computed(() => {
  if (!selectedNodeId.value) return [] as any[]
  const system = nodeSubsystem(selectedNodeId.value)
  return deviceNodes.value.filter((n) => nodeSubsystem(n.id) === system)
})
const pagerState = computed(() => {
  const idx = peers.value.findIndex((n) => n.id === selectedNodeId.value)
  return { index: idx < 0 ? 0 : idx, total: peers.value.length }
})

const listItems = computed(() => {
  if (!activeSubsystem.value || activeSubsystem.value === 'floor') return []
  const itemById = new Map((activeItems.value || []).map((it) => [String(it.id), it]))
  return deviceNodes.value
    .filter((n) => nodeSubsystem(n.id) === activeSubsystem.value)
    .map((n) => {
      const b = bindingByNode.value.get(n.id)
      const item = b?.options?.item_id != null ? itemById.get(String(b.options.item_id)) : null
      const visual = item?.deviceVisual
      return {
        node: n,
        icon: DOMAIN_ICON[b?.adapter || ''] || SUBSYSTEM_ICON[activeSubsystem.value!] || 'mdi:devices',
        roomName: nodeRoomName(n.id),
        stateText: sourceLabel(visual) === '未绑定设备' ? '未绑定' : String(visual?.stateText || (visual?.on ? '开启' : '关闭')),
        on: visual?.on === true || visual?.on === 1 || visual?.on === 'on'
      }
    })
})

const dataSource = computed(() => {
  if (demoMode.value) return { key: 'demo', label: '演示数据 · 本地模拟' }
  const list = (activeItems.value || []).filter((i) => i.deviceVisual)
  if (!list.length) return { key: 'demo', label: '演示数据 · 本地模拟' }
  const ha = list.filter((i) => i.deviceVisual.source === 'ha').length
  if (ha === 0) return { key: 'demo', label: '演示数据 · 本地模拟' }
  if (ha === list.length) return { key: 'live', label: '实时设备 · Home Assistant' }
  return { key: 'mixed', label: `实时 ${ha}/${list.length} · 混合` }
})

const hoverText = computed(() => {
  if (!hover.value) return ''
  const n = nodeMap.value.get(hover.value.nodeId)
  if (!n) return ''
  return `${n.name} · ${nodeRoomName(n.id)}`
})

const floorPolygons = (rooms: any[]): string[] => {
  const polys: number[][][] = []
  let minX = Infinity
  let minY = Infinity
  let maxX = -Infinity
  let maxY = -Infinity
  for (const r of rooms || []) {
    const pts = roomPolygonPx(r)
    if (pts.length < 3) continue
    for (const p of pts) {
      minX = Math.min(minX, p.x)
      minY = Math.min(minY, p.y)
      maxX = Math.max(maxX, p.x)
      maxY = Math.max(maxY, p.y)
    }
    polys.push(pts.map((p) => [p.x, p.y]))
  }
  if (!polys.length) return []
  const w = Math.max(1, maxX - minX)
  const h = Math.max(1, maxY - minY)
  const scale = Math.min(86 / w, 56 / h)
  const ox = (100 - w * scale) / 2
  const oy = (70 - h * scale) / 2
  return polys.map((poly) =>
    poly.map(([x, y]) => `${((x - minX) * scale + ox).toFixed(1)},${((y - minY) * scale + oy).toFixed(1)}`).join(' ')
  )
}
const floorCards = computed(() =>
  (activeFloors.value || []).map((f) => ({
    id: f.id,
    name: f.name || `楼层 ${f.floorIndex != null ? f.floorIndex + 1 : ''}`.trim(),
    active: String(f.id) === String(activeFloorId.value),
    polys: floorPolygons(f.rooms || [])
  }))
)

// ===== 场景实例 =====
let scene: TwinScene | null = null
let disposed = false
let lastFloorId: any = null

const refreshStats = () => {
  if (!scene) return
  // 等待场景下一帧渲染完成后再读取 renderer.info，避免读到上一帧/上一风格的统计
  requestAnimationFrame(() => {
    if (!scene) return
    stats.value = scene.getStats()
  })
}

const ensureOfficeKit = async () => {
  if (!needOfficeKit.value || officeKit.value || kitLoading.value) return
  kitLoading.value = true
  kitError.value = ''
  try {
    officeKit.value = await loadOfficeKit()
  } catch (err: any) {
    kitError.value = err?.message || '网络异常'
    officeKit.value = null
  } finally {
    kitLoading.value = false
  }
}

const startScene = async () => {
  if (!canvasHost.value || disposed) return
  loading.value = true
  errorText.value = ''
  try {
    await loadThreeKit()
    if (needOfficeKit.value) await ensureOfficeKit()
    if (disposed) return
    if (!canvasHost.value) return
    scene?.dispose()
    scene = new TwinScene({
      host: canvasHost.value,
      manifest: manifest.value,
      plan: planInput.value,
      systems: systems.value,
      quality: qualityLocal.value,
      reducedMotion,
      style: effectiveStyle.value,
      officeKit: officeKit.value,
      callbacks: {
        onPick: (nodeId) => selectNode(nodeId),
        onHover: (h) => {
          hover.value = h
        },
        onFallback: (reason) => {
          if (disposed) return
          errorText.value = reason
          emit('fallback', reason)
        }
      }
    })
    await scene.init()
    scene.setCutHeight(cutHeightM.value)
    if (disposed) {
      scene.dispose()
      scene = null
      return
    }
    lastFloorId = activeFloorplan.value?.id
    loading.value = false
    modelSource.value = 'procedural'
    importedName.value = ''
    cutawaySupported.value = true
    cutaway.value = true
    applyFilter()
    refreshStats()
  } catch (err: any) {
    loading.value = false
    errorText.value = err?.message || '3D 数字孪生初始化失败'
    emit('fallback', errorText.value)
  }
}

const retryInit = () => {
  if (scene) {
    scene.dispose()
    scene = null
  }
  startScene()
}

// ===== 过滤 =====
const allowedSystems = computed<Set<string> | null>(() => {
  if (activeSubsystem.value && activeSubsystem.value !== 'floor') return new Set([activeSubsystem.value])
  if (!activeSubsystem.value && activeModule.value !== 'devices') {
    const m = MODULES.find((x) => x.id === activeModule.value)
    return m?.systems ? new Set(m.systems) : null
  }
  return null
})
const applyFilter = () => {
  scene?.setFilter(allowedSystems.value)
}
const clearFilter = () => {
  activeSubsystem.value = null
  activeModule.value = 'devices'
  applyFilter()
}
const pickModule = (id: string) => {
  activeSubsystem.value = null
  activeModule.value = id
  applyFilter()
}
const pickSubsystem = (id: string) => {
  if (id === 'floor') {
    activeSubsystem.value = null
    activeModule.value = 'devices'
    selectNode(null)
    scene?.resetView()
    applyFilter()
    return
  }
  activeSubsystem.value = activeSubsystem.value === id ? null : id
  activeModule.value = activeSubsystem.value ? '' : 'devices'
  applyFilter()
}

// ===== 选中 / 翻页 =====
const selectNode = (nodeId: string | null, focus = true) => {
  if (!nodeId) {
    selectedNodeId.value = null
    scene?.setSelected(null, true)
    return
  }
  const node = nodeMap.value.get(nodeId)
  if (!node || node.kind === 'room') return
  if (allowedSystems.value && !allowedSystems.value.has(nodeSubsystem(nodeId))) {
    clearFilter()
  }
  selectedNodeId.value = nodeId
  scene?.setSelected(nodeId, focus)
  searchOpen.value = false
}
const selectFromList = (nodeId: string) => {
  selectNode(nodeId, true)
}
const stepPeer = (dir: number) => {
  if (!selectedNodeId.value) return
  const list = peers.value
  if (list.length < 2) return
  const idx = list.findIndex((n) => n.id === selectedNodeId.value)
  const next = list[(idx + dir + list.length) % list.length]
  selectNode(next.id, true)
}

// ===== 工具栏动作 =====
const toggleWalk = () => {
  if (!scene) return
  if (walkMode.value) {
    scene.exitWalk()
    walkMode.value = false
  } else {
    if (scene.enterWalk()) {
      walkMode.value = true
      searchOpen.value = false
      modelOpen.value = false
      hover.value = null
    }
  }
}
const setWalkDir = (dir: 'forward' | 'back' | 'left' | 'right', pressed: boolean) => {
  scene?.setWalkInput(dir, pressed)
}
const toggleCutaway = () => {
  if (!scene || !cutawaySupported.value) return
  cutaway.value = !cutaway.value
  scene.setCutaway(cutaway.value)
}
const onCutHeightChange = () => {
  if (!scene) return
  scene.setCutHeight(cutHeightM.value)
}
const resetView = () => {
  if (!scene) return
  if (walkMode.value) toggleWalk()
  activeSubsystem.value = null
  activeModule.value = 'devices'
  scene.setFilter(null)
  selectedNodeId.value = null
  scene.setSelected(null, false)
  scene.resetView()
}

// ===== 控制下发 =====
const sendControl = async (service: string, data?: Record<string, any>) => {
  const item = selectedItem.value
  if (!item) return { ok: false, message: '点位不存在' }
  if (demoMode.value) {
    // 内置演示：本地预演，不发任何请求
    const next = applyLocalControl(item, { service, data })
    if (!next) return { ok: false, message: '演示模式暂不支持该控制项' }
    scene?.applyStates(activeItems.value)
    refreshStats()
    return { ok: true }
  }
  if (!props.controlRequest) return { ok: false, message: '当前场景不支持设备控制' }
  try {
    const res = await props.controlRequest(item, { service, data })
    return res || { ok: true }
  } catch (err: any) {
    return { ok: false, message: err?.message || '控制下发失败' }
  }
}

// ===== 搜索 =====
const searchResults = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const out: Array<{ key: string; type: 'device' | 'room'; nodeId?: string; roomId?: string; name: string; sub: string; icon: string }> = []
  for (const room of manifest.value.rooms || []) {
    if (!q || room.name.toLowerCase().includes(q)) {
      out.push({
        key: `room-${room.id}`,
        type: 'room',
        roomId: room.id,
        name: room.name,
        sub: `${room.area_m2 ? `${room.area_m2} ㎡` : '房间'} · 点击定位`,
        icon: 'mdi:floor-plan'
      })
    }
  }
  for (const n of deviceNodes.value) {
    const roomName = nodeRoomName(n.id)
    if (!q || n.name.toLowerCase().includes(q) || roomName.toLowerCase().includes(q)) {
      const b = bindingByNode.value.get(n.id)
      out.push({
        key: `node-${n.id}`,
        type: 'device',
        nodeId: n.id,
        name: n.name,
        sub: `${roomName} · ${SUBSYSTEM_LABEL[nodeSubsystem(n.id)] || '设备'}`,
        icon: DOMAIN_ICON[b?.adapter || ''] || SUBSYSTEM_ICON[nodeSubsystem(n.id)] || 'mdi:devices'
      })
    }
  }
  return out.slice(0, 24)
})
const openSearch = () => {
  searchQuery.value = ''
  searchIndex.value = 0
  searchOpen.value = true
  nextTick(() => searchInput.value?.focus())
}
const onSearchKey = (e: KeyboardEvent) => {
  if (e.key === 'ArrowDown') {
    e.preventDefault()
    const total = searchResults.value.length
    if (total) searchIndex.value = (searchIndex.value + 1) % total
  } else if (e.key === 'ArrowUp') {
    e.preventDefault()
    const total = searchResults.value.length
    if (total) searchIndex.value = (searchIndex.value - 1 + total) % total
  } else if (e.key === 'Enter') {
    e.preventDefault()
    const hit = searchResults.value[searchIndex.value]
    if (hit) selectSearchResult(hit)
  } else if (e.key === 'Escape') {
    e.preventDefault()
    searchOpen.value = false
  }
}
const selectSearchResult = (r: { type: 'device' | 'room'; nodeId?: string; roomId?: string }) => {
  searchOpen.value = false
  if (r.type === 'device' && r.nodeId) {
    selectNode(r.nodeId, true)
  } else if (r.type === 'room' && r.roomId) {
    selectedNodeId.value = null
    scene?.setSelected(null, false)
    scene?.focusRoom(r.roomId)
  }
}

// ===== 模型导入 / 导出 =====
const openModel = async () => {
  modelOpen.value = true
  exportNote.value = ''
  importNote.value = ''
  importDiagnostics.value = []
  await nextTick()
  refreshStats()
}
const downloadBlob = (filename: string, blob: Blob) => {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 5000)
}
const doExport = async () => {
  if (!scene || exporting.value || modelSource.value === 'glb') return
  exporting.value = true
  exportNote.value = ''
  try {
    const res = await scene.exportScene()
    if (!res) {
      exportNote.value = '当前场景无法导出（缺少方案几何数据）'
      return
    }
    downloadBlob('scene.glb', res.glb)
    downloadBlob('twin.json', new Blob([JSON.stringify(res.manifest, null, 2)], { type: 'application/json' }))
    exportNote.value = `已导出 scene.glb（${(res.glb.size / 1024).toFixed(0)} KB）+ twin.json，可导入 Blender 二次编辑后再导入`
  } catch (err: any) {
    exportNote.value = `导出失败：${err?.message || '未知错误'}`
  } finally {
    exporting.value = false
  }
}
const onManifestPick = (e: Event) => {
  const input = e.target as HTMLInputElement
  manifestFile.value = input.files?.[0] || null
  importNote.value = ''
  importDiagnostics.value = []
}
const onGlbPick = (e: Event) => {
  const input = e.target as HTMLInputElement
  glbFile.value = input.files?.[0] || null
  importNote.value = ''
  importDiagnostics.value = []
}
const doImport = async () => {
  if (!scene || importing.value) return
  if (!manifestFile.value || !glbFile.value) {
    importNote.value = '请同时选择 twin.json 与 scene.glb'
    return
  }
  importing.value = true
  importNote.value = ''
  importDiagnostics.value = []
  try {
    let raw: any
    try {
      raw = JSON.parse(await manifestFile.value.text())
    } catch {
      importDiagnostics.value = [{ level: 'error', path: '$', message: 'twin.json 不是合法的 JSON 文件' }]
      importNote.value = 'twin.json 解析失败'
      return
    }
    const validated = validateTwinManifest(raw)
    importDiagnostics.value = validated.diagnostics.slice()
    if (!validated.manifest) {
      importNote.value = 'twin.json 未通过 TwinManifest 0.2.0 校验，请查看下方诊断'
      return
    }
    const buf = await glbFile.value.arrayBuffer()
    const sceneDiags = await scene.loadImported(validated.manifest, buf)
    importDiagnostics.value = [...validated.diagnostics, ...sceneDiags]
    modelSource.value = 'glb'
    importedName.value = validated.manifest.name || validated.manifest.id
    selectedNodeId.value = null
    activeSubsystem.value = null
    activeModule.value = 'devices'
    scene.setFilter(null)
    cutawaySupported.value = false
    cutaway.value = false
    importNote.value = `已载入 ${manifestFile.value.name} + ${glbFile.value.name}（${(buf.byteLength / 1024).toFixed(0)} KB）`
    await nextTick()
    refreshStats()
  } catch (err: any) {
    importDiagnostics.value = [
      ...importDiagnostics.value,
      { level: 'error', path: 'scene.glb', message: err?.message || '模型加载失败' }
    ]
    importNote.value = '模型加载失败，已保留原场景'
  } finally {
    importing.value = false
  }
}
const restoreAuto = async () => {
  if (!scene) return
  scene.restoreAutoPlan()
  modelSource.value = 'procedural'
  importedName.value = ''
  selectedNodeId.value = null
  importNote.value = '已恢复为方案自动生成的户型'
  cutawaySupported.value = true
  cutaway.value = true
  await nextTick()
  refreshStats()
}
const onQualityChange = () => {
  scene?.setQuality(qualityLocal.value)
  refreshStats()
}

// ===== 场景风格 / 内置办公演示 =====
const applyLookLook = async (style: 'auto' | 'home' | 'office') => {
  styleSel.value = style
  sceneOpen.value = true
  if (style === 'auto' || style === 'office') {
    if (needOfficeKit.value) await ensureOfficeKit()
  }
  if (scene && !loading.value) {
    scene.applyLook(effectiveStyle.value, officeKit.value)
    applyFilter()
    await nextTick()
    refreshStats()
  }
}
const pickDemoFloor = async (idx: number) => {
  if (!demoPlanData.value || idx === demoFloorIdx.value) return
  demoFloorIdx.value = idx
  if (!scene) return
  lastFloorId = activeFloorplan.value?.id
  selectedNodeId.value = null
  hover.value = null
  walkMode.value = false
  if (needOfficeKit.value) await ensureOfficeKit()
  scene.setLook(effectiveStyle.value, officeKit.value)
  scene.rebuildPlan(manifest.value, planInput.value, systems.value)
  applyFilter()
  await nextTick()
  refreshStats()
}
const enterDemo = async () => {
  if (!demoPlanData.value) demoPlanData.value = buildOfficeDemo()
  styleBeforeDemo.value = styleSel.value
  demoFloorIdx.value = 0
  demoMode.value = true
  styleSel.value = 'office'
  sceneOpen.value = false
  selectedNodeId.value = null
  hover.value = null
  walkMode.value = false
  searchOpen.value = false
  if (!scene) return
  loading.value = true
  try {
    if (needOfficeKit.value) await ensureOfficeKit()
    lastFloorId = activeFloorplan.value?.id
    scene.setLook(effectiveStyle.value, officeKit.value)
    scene.rebuildPlan(manifest.value, planInput.value, systems.value)
    applyFilter()
  } finally {
    loading.value = false
    await nextTick()
    refreshStats()
  }
}
const exitDemo = async () => {
  if (!demoMode.value) return
  demoMode.value = false
  styleSel.value = styleBeforeDemo.value
  demoFloorIdx.value = 0
  selectedNodeId.value = null
  hover.value = null
  walkMode.value = false
  sceneOpen.value = false
  if (!scene) return
  loading.value = true
  try {
    if (needOfficeKit.value) await ensureOfficeKit()
    lastFloorId = activeFloorplan.value?.id
    scene.setLook(effectiveStyle.value, officeKit.value)
    scene.rebuildPlan(manifest.value, planInput.value, systems.value)
    applyFilter()
  } finally {
    loading.value = false
    await nextTick()
    refreshStats()
  }
}
const onFloorPick = (id: any) => {
  if (demoMode.value && demoPlanData.value) {
    const idx = demoPlanData.value.floors.findIndex((f) => String(f.id) === String(id))
    if (idx >= 0) pickDemoFloor(idx)
    return
  }
  emit('floorChange', id)
}

// ===== 键盘快捷键 =====
const onKeyDown = (e: KeyboardEvent) => {
  const target = e.target as HTMLElement | null
  const typing = !!target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable)
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
    // 全局 RouterSearch（App.vue）也监听 Ctrl/Cmd+K；捕获阶段截住，避免菜单搜索盖住孪生搜索
    e.preventDefault()
    e.stopPropagation()
    openSearch()
    return
  }
  if (e.key === 'Escape') {
    if (searchOpen.value) {
      searchOpen.value = false
      return
    }
    if (sceneOpen.value) {
      sceneOpen.value = false
      return
    }
    if (modelOpen.value) {
      modelOpen.value = false
      return
    }
    if (walkMode.value) {
      toggleWalk()
      return
    }
    if (selectedNodeId.value) {
      selectNode(null)
      return
    }
    if (activeSubsystem.value) clearFilter()
    return
  }
  if (typing) return
  if ((e.key === '[' || e.key === ']') && selectedNodeId.value) {
    e.preventDefault()
    stepPeer(e.key === ']' ? 1 : -1)
  }
}

// ===== 监听数据变化 =====
const geometrySig = computed(() =>
  JSON.stringify({
    fp: props.floorplan?.id,
    fjs: props.floorplan?.furnitureJson || '',
    rooms: (props.rooms || []).map((r) => [r.id, r.name, r.shapeType, r.rectX, r.rectY, r.rectW, r.rectH, r.polygon]),
    walls: (props.walls || []).map((w) => [
      w.id,
      w.x1,
      w.y1,
      w.x2,
      w.y2,
      w.thicknessPx,
      w.realThicknessM,
      (w.openings || []).map((o: any) => [o.offsetRatio, o.widthPx, o.openingType, o.heightM])
    ]),
    items: (props.items || []).map((i) => [i.id, i.posX, i.posY, i.productName, i.pointType, i.roomId])
  })
)
watch(geometrySig, () => {
  if (!scene || loading.value || demoMode.value) return
  const floorId = props.floorplan?.id
  const floorChanged = String(floorId) !== String(lastFloorId)
  lastFloorId = floorId
  if (floorChanged) {
    scene.rebuildPlan(manifest.value, planInput.value, systems.value)
    selectedNodeId.value = null
    hover.value = null
    modelSource.value = 'procedural'
    importedName.value = ''
    walkMode.value = false
    cutawaySupported.value = true
    cutaway.value = true
  } else if (planInput.value) {
    scene.updatePlanData(planInput.value, manifest.value, systems.value)
  }
  applyFilter()
  nextTick(refreshStats)
})

const stateSig = computed(() =>
  JSON.stringify(
    (props.items || []).map((i) => [
      i.id,
      i.deviceVisual
        ? [
            i.deviceVisual.on,
            i.deviceVisual.available,
            i.deviceVisual.brightnessPct,
            i.deviceVisual.colorTempK,
            i.deviceVisual.rgbHex,
            i.deviceVisual.positionPct,
            i.deviceVisual.fanSpeed,
            i.deviceVisual.hvacMode,
            i.deviceVisual.targetTemp,
            i.deviceVisual.currentTemp,
            i.deviceVisual.stateText,
            i.deviceVisual.numericValue,
            i.deviceVisual.unit,
            i.deviceVisual.source
          ]
        : null
    ])
  )
)
watch(stateSig, () => {
  if (!scene || loading.value || demoMode.value) return
  scene.applyStates(props.items || [])
  refreshStats()
})

watch(
  () => props.quality,
  (q) => {
    if (!q) return
    qualityLocal.value = q
    scene?.setQuality(q)
  }
)

onMounted(() => {
  window.addEventListener('keydown', onKeyDown, true)
  startScene()
})

onBeforeUnmount(() => {
  disposed = true
  window.removeEventListener('keydown', onKeyDown, true)
  if (scene) {
    scene.dispose()
    scene = null
  }
})

/** 对外能力：导出固定 PPT / 嵌入页截图时抓取当前 3D 画面 */
const captureSnapshot = (): string | null => {
  if (!scene || loading.value || errorText.value) return null
  return scene.captureSnapshot(1600, 900, 0.88)
}
const isTwinReady = () => !loading.value && !errorText.value && !!scene
defineExpose({ captureSnapshot, isTwinReady })
</script>

<style scoped lang="scss">
.twin {
  &.is-minimal {
    .twin-top,
    .twin-rail,
    .twin-list,
    .twin-right,
    .twin-dpad,
    .twin-hint,
    .twin-hover {
      display: none !important;
    }
  }
  --tw-accent: var(--color-palette-2f7cf6);
  --tw-ink: var(--color-palette-1f2a3d);
  --tw-sub: var(--color-palette-64748b);
  --tw-line: rgba(148, 163, 184, 0.24);
  --tw-surface: rgba(255, 255, 255, 0.9);
  position: absolute;
  inset: 0;
  z-index: 3;
  overflow: hidden;
  color: var(--tw-ink);
  font-family: system-ui, -apple-system, 'PingFang SC', 'Microsoft YaHei', sans-serif;
  background: radial-gradient(120% 90% at 50% 0%, var(--color-palette-f7f9fc) 0%, var(--color-palette-e7edf4) 56%, var(--color-palette-dde6f0) 100%);
  user-select: none;
  -webkit-user-select: none;

  &__canvas {
    position: absolute;
    inset: 0;
    cursor: grab;
    &:active {
      cursor: grabbing;
    }
  }
  &.is-walk &__canvas {
    cursor: crosshair;
  }
}

/* ===== 顶部 ===== */
.twin-top {
  position: absolute;
  top: 12px;
  left: 12px;
  right: 12px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr);
  align-items: center;
  gap: 10px;
  z-index: 12;
  pointer-events: none;
  > * {
    pointer-events: auto;
  }
}

.twin-brand {
  justify-self: start;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 6px 12px 6px 7px;
  border-radius: 999px;
  background: var(--tw-surface);
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow: 0 10px 28px -14px rgba(31, 42, 61, 0.35), 0 1px 4px rgba(31, 42, 61, 0.06);
  backdrop-filter: blur(14px);
  min-width: 0;

  &__logo {
    width: 32px;
    height: 32px;
    border-radius: 50%;
    display: grid;
    place-items: center;
    background: linear-gradient(135deg, var(--color-palette-2f7cf6), var(--color-palette-5aa0ff));
    color: var(--color-palette-ffffff);
    flex-shrink: 0;
    box-shadow: 0 4px 10px -4px rgba(47, 124, 246, 0.7);
  }
  &__text {
    display: flex;
    flex-direction: column;
    line-height: 1.25;
    min-width: 0;
    b {
      font-size: 13px;
      font-weight: 650;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 180px;
    }
    small {
      font-size: 10.5px;
      color: var(--tw-sub);
      white-space: nowrap;
    }
  }
}

.twin-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 600;
  white-space: nowrap;
  background: rgba(100, 116, 139, 0.1);
  color: var(--color-palette-526071);
  &__dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: currentColor;
  }
  &.is-demo {
    background: rgba(255, 180, 84, 0.16);
    color: var(--color-palette-a16207);
  }
  &.is-live {
    background: rgba(52, 199, 89, 0.14);
    color: var(--color-palette-15803d);
  }
  &.is-mixed {
    background: rgba(47, 124, 246, 0.12);
    color: var(--color-palette-1d4ed8);
  }
}

.twin-modules {
  display: inline-flex;
  padding: 4px;
  gap: 2px;
  border-radius: 999px;
  background: var(--tw-surface);
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow: 0 10px 28px -14px rgba(31, 42, 61, 0.35), 0 1px 4px rgba(31, 42, 61, 0.06);
  backdrop-filter: blur(14px);

  &__btn {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    height: 30px;
    padding: 0 13px;
    border: none;
    border-radius: 999px;
    background: transparent;
    color: var(--color-palette-5b6b80);
    font-size: 12.5px;
    font-weight: 600;
    cursor: pointer;
    transition: background 0.18s, color 0.18s, box-shadow 0.18s;
    white-space: nowrap;
    &.is-active {
      background: linear-gradient(135deg, var(--color-palette-2f7cf6), var(--color-palette-5aa0ff));
      color: var(--color-palette-ffffff);
      box-shadow: 0 4px 10px -4px rgba(47, 124, 246, 0.65);
    }
    &:hover:not(.is-active) {
      background: rgba(47, 124, 246, 0.08);
      color: var(--tw-accent);
    }
    &:focus-visible {
      outline: 2px solid var(--tw-accent);
      outline-offset: 1px;
    }
  }
}

.twin-tools {
  justify-self: end;
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 4px;
  border-radius: 999px;
  background: var(--tw-surface);
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow: 0 10px 28px -14px rgba(31, 42, 61, 0.35), 0 1px 4px rgba(31, 42, 61, 0.06);
  backdrop-filter: blur(14px);
}

.twin-cut-slider {
  width: 120px;
  margin: 0 8px;
}

.twin-tool {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 30px;
  padding: 0 10px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--color-palette-526071);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s, color 0.16s;
  white-space: nowrap;
  &:hover:not(:disabled) {
    background: rgba(47, 124, 246, 0.09);
    color: var(--tw-accent);
  }
  &.is-active {
    background: rgba(47, 124, 246, 0.14);
    color: var(--tw-accent);
  }
  &:disabled {
    opacity: 0.35;
    cursor: default;
  }
  &:focus-visible {
    outline: 2px solid var(--tw-accent);
    outline-offset: 1px;
  }
}

/* ===== 左侧子系统栏 ===== */
.twin-rail {
  position: absolute;
  left: 12px;
  top: 78px;
  bottom: 78px;
  z-index: 11;
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 6px;
  border-radius: 20px;
  background: var(--tw-surface);
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow: 0 12px 32px -16px rgba(31, 42, 61, 0.35), 0 1px 4px rgba(31, 42, 61, 0.06);
  backdrop-filter: blur(14px);
  overflow-y: auto;
  scrollbar-width: none;
  &::-webkit-scrollbar {
    display: none;
  }

  &__btn {
    position: relative;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 2px;
    width: 52px;
    padding: 5px 2px 4px;
    border: none;
    border-radius: 13px;
    background: transparent;
    color: var(--color-palette-5b6b80);
    cursor: pointer;
    transition: background 0.16s, color 0.16s;
    flex-shrink: 0;
    &:hover {
      background: rgba(47, 124, 246, 0.08);
      color: var(--tw-accent);
    }
    &.is-active {
      background: rgba(47, 124, 246, 0.12);
      color: var(--tw-accent);
      .twin-rail__ico {
        background: linear-gradient(135deg, var(--color-palette-2f7cf6), var(--color-palette-5aa0ff));
        color: var(--color-palette-ffffff);
        box-shadow: 0 4px 10px -4px rgba(47, 124, 246, 0.7);
      }
    }
    &:focus-visible {
      outline: 2px solid var(--tw-accent);
      outline-offset: 1px;
    }
  }
  &__ico {
    width: 30px;
    height: 30px;
    border-radius: 50%;
    display: grid;
    place-items: center;
    background: rgba(148, 163, 184, 0.14);
    transition: background 0.18s, color 0.18s, box-shadow 0.18s;
  }
  &__label {
    font-size: 10px;
    font-weight: 600;
    line-height: 1.15;
    max-width: 48px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  &__count {
    position: absolute;
    top: 3px;
    right: 3px;
    min-width: 14px;
    height: 14px;
    padding: 0 3px;
    border-radius: 999px;
    background: rgba(47, 124, 246, 0.18);
    color: var(--tw-accent);
    font-size: 9px;
    font-style: normal;
    font-weight: 700;
    line-height: 14px;
    text-align: center;
  }
}

/* ===== 分类清单 ===== */
.twin-list {
  position: absolute;
  left: 82px;
  top: 78px;
  width: 264px;
  max-height: calc(100% - 170px);
  z-index: 11;
  display: flex;
  flex-direction: column;
  border-radius: 18px;
  background: var(--tw-surface);
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow: 0 14px 36px -18px rgba(31, 42, 61, 0.35);
  backdrop-filter: blur(14px);
  overflow: hidden;

  &__head {
    display: flex;
    align-items: center;
    gap: 7px;
    padding: 11px 12px;
    border-bottom: 1px solid var(--tw-line);
    color: var(--color-palette-334155);
    font-size: 13px;
    b {
      flex: 1;
      font-weight: 650;
    }
  }
  &__count {
    font-size: 11px;
    font-weight: 700;
    color: var(--tw-accent);
    background: rgba(47, 124, 246, 0.12);
    border-radius: 999px;
    padding: 1px 7px;
  }
  &__body {
    overflow-y: auto;
    padding: 6px;
    display: flex;
    flex-direction: column;
    gap: 2px;
  }
  &__item {
    display: flex;
    align-items: center;
    gap: 9px;
    padding: 7px 8px;
    border: none;
    border-radius: 11px;
    background: transparent;
    text-align: left;
    cursor: pointer;
    transition: background 0.15s;
    &:hover,
    &.is-active {
      background: rgba(47, 124, 246, 0.1);
    }
    &:focus-visible {
      outline: 2px solid var(--tw-accent);
      outline-offset: -2px;
    }
  }
  &__ico {
    width: 30px;
    height: 30px;
    border-radius: 10px;
    display: grid;
    place-items: center;
    background: rgba(148, 163, 184, 0.14);
    color: var(--color-palette-64748b);
    flex-shrink: 0;
    &.is-on {
      background: rgba(47, 124, 246, 0.14);
      color: var(--tw-accent);
    }
  }
  &__text {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    line-height: 1.3;
    b {
      font-size: 12.5px;
      font-weight: 600;
      color: var(--tw-ink);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    small {
      font-size: 10.5px;
      color: var(--tw-sub);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
  }
  &__arrow {
    color: var(--color-palette-b6c2d2);
    flex-shrink: 0;
  }
  &__empty {
    padding: 22px 14px;
    text-align: center;
    font-size: 12px;
    color: var(--tw-sub);
  }
}

.tw-close-btn {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  border: none;
  background: transparent;
  color: var(--color-palette-7a889b);
  display: grid;
  place-items: center;
  cursor: pointer;
  &:hover {
    background: rgba(100, 116, 139, 0.12);
    color: var(--tw-ink);
  }
  &:focus-visible {
    outline: 2px solid var(--tw-accent);
    outline-offset: 1px;
  }
}

/* ===== 右侧栏 ===== */
.twin-right {
  position: absolute;
  top: 78px;
  right: 12px;
  z-index: 11;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 10px;
  max-height: calc(100% - 170px);
  pointer-events: none;
  > * {
    pointer-events: auto;
  }
}

.twin-floors {
  width: 212px;
  padding: 8px;
  border-radius: 18px;
  background: var(--tw-surface);
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow: 0 12px 32px -16px rgba(31, 42, 61, 0.32), 0 1px 4px rgba(31, 42, 61, 0.06);
  backdrop-filter: blur(14px);
  &__head {
    display: flex;
    align-items: center;
    gap: 5px;
    padding: 2px 6px 7px;
    font-size: 11px;
    font-weight: 600;
    color: var(--tw-sub);
  }
  &__row {
    display: flex;
    align-items: center;
    gap: 9px;
    width: 100%;
    padding: 6px 8px;
    border: none;
    border-radius: 12px;
    background: transparent;
    cursor: pointer;
    color: var(--color-palette-526071);
    transition: background 0.15s;
    &:hover {
      background: rgba(47, 124, 246, 0.08);
    }
    &.is-active {
      background: rgba(47, 124, 246, 0.12);
      color: var(--tw-accent);
      font-weight: 650;
    }
    &:focus-visible {
      outline: 2px solid var(--tw-accent);
      outline-offset: -2px;
    }
  }
  &__thumb {
    width: 52px;
    height: 36px;
    flex-shrink: 0;
  }
  &__name {
    flex: 1;
    text-align: left;
    font-size: 12.5px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
}

/* ===== 漫游方向盘 ===== */
.twin-dpad {
  position: absolute;
  left: 50%;
  bottom: 78px;
  transform: translateX(-50%);
  z-index: 12;
  display: grid;
  grid-template-columns: repeat(3, 44px);
  grid-template-rows: repeat(2, 44px);
  gap: 5px;

  &__btn {
    width: 44px;
    height: 44px;
    border-radius: 14px;
    border: 1px solid rgba(255, 255, 255, 0.72);
    background: rgba(255, 255, 255, 0.86);
    color: var(--color-palette-334155);
    display: grid;
    place-items: center;
    cursor: pointer;
    box-shadow: 0 8px 20px -10px rgba(31, 42, 61, 0.35);
    backdrop-filter: blur(10px);
    touch-action: none;
    user-select: none;
    &:active {
      background: var(--color-palette-2f7cf6);
      color: var(--color-palette-ffffff);
    }
    &--up {
      grid-column: 2;
      grid-row: 1;
    }
    &--left {
      grid-column: 1;
      grid-row: 2;
    }
    &--down {
      grid-column: 2;
      grid-row: 2;
    }
    &--right {
      grid-column: 3;
      grid-row: 2;
    }
  }
}

/* ===== 底部提示 ===== */
.twin-hint {
  position: absolute;
  left: 50%;
  bottom: 82px;
  transform: translateX(-50%);
  z-index: 9;
  padding: 5px 14px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.7);
  color: var(--color-palette-64748b);
  font-size: 11.5px;
  font-weight: 500;
  white-space: nowrap;
  backdrop-filter: blur(8px);
  pointer-events: none;
  max-width: calc(100vw - 32px);
  overflow: hidden;
  text-overflow: ellipsis;
}
.twin.is-walk .twin-hint {
  bottom: 196px;
}

/* ===== 悬停提示 ===== */
.twin-hover {
  position: fixed;
  z-index: 30;
  transform: translate(-50%, calc(-100% - 14px));
  padding: 5px 10px;
  border-radius: 9px;
  background: rgba(23, 32, 46, 0.88);
  color: var(--color-palette-ffffff);
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
  pointer-events: none;
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.25);
}

/* ===== 弹层：搜索 / 模型 ===== */
.twin-modal {
  position: absolute;
  inset: 0;
  z-index: 40;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: 86px 16px 24px;
  background: rgba(15, 23, 42, 0.28);
  backdrop-filter: blur(3px);
}

.twin-search {
  width: min(520px, 100%);
  border-radius: 20px;
  background: var(--color-palette-ffffff);
  box-shadow: 0 24px 60px -20px rgba(15, 23, 42, 0.45);
  overflow: hidden;

  &__bar {
    display: flex;
    align-items: center;
    gap: 9px;
    padding: 13px 16px;
    border-bottom: 1px solid var(--tw-line);
    color: var(--color-palette-7a889b);
    input {
      flex: 1;
      border: none;
      outline: none;
      font-size: 14px;
      color: var(--tw-ink);
      background: transparent;
      user-select: text;
      &::placeholder {
        color: var(--color-palette-9aa7b8);
      }
    }
    kbd {
      font-family: inherit;
      font-size: 10.5px;
      padding: 2px 6px;
      border-radius: 6px;
      background: var(--color-palette-eef2f8);
      color: var(--color-palette-7a889b);
    }
  }
  &__list {
    max-height: 340px;
    overflow-y: auto;
    padding: 6px;
  }
  &__row {
    display: flex;
    align-items: center;
    gap: 10px;
    width: 100%;
    padding: 8px 10px;
    border: none;
    border-radius: 12px;
    background: transparent;
    text-align: left;
    cursor: pointer;
    &.is-active,
    &:hover {
      background: rgba(47, 124, 246, 0.1);
    }
  }
  &__ico {
    width: 32px;
    height: 32px;
    border-radius: 10px;
    display: grid;
    place-items: center;
    background: rgba(47, 124, 246, 0.1);
    color: var(--tw-accent);
    flex-shrink: 0;
  }
  &__text {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    line-height: 1.3;
    b {
      font-size: 13px;
      font-weight: 600;
      color: var(--tw-ink);
    }
    small {
      font-size: 11px;
      color: var(--tw-sub);
    }
  }
  &__tag {
    font-size: 10.5px;
    font-weight: 600;
    color: var(--color-palette-64748b);
    background: var(--color-palette-eef2f8);
    border-radius: 999px;
    padding: 2px 8px;
  }
  &__empty {
    padding: 26px 12px;
    text-align: center;
    color: var(--tw-sub);
    font-size: 12.5px;
  }
}

.twin-model {
  width: min(720px, 100%);
  max-height: calc(100vh - 120px);
  overflow-y: auto;
  border-radius: 22px;
  background: var(--color-palette-ffffff);
  box-shadow: 0 24px 60px -20px rgba(15, 23, 42, 0.45);
  padding: 16px 18px 18px;
  user-select: text;

  &__head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 10px;
    margin-bottom: 12px;
    b {
      display: block;
      font-size: 15px;
      font-weight: 700;
      color: var(--tw-ink);
    }
    small {
      display: block;
      margin-top: 2px;
      font-size: 11.5px;
      color: var(--tw-sub);
    }
  }
  &__grid {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 12px;
  }
  &__card {
    padding: 12px;
    border-radius: 14px;
    background: var(--color-palette-f6f8fc);
    border: 1px solid rgba(148, 163, 184, 0.18);
    display: flex;
    flex-direction: column;
    gap: 8px;
    h4 {
      margin: 0;
      display: flex;
      align-items: center;
      gap: 6px;
      font-size: 13px;
      font-weight: 650;
      color: var(--color-palette-334155);
    }
    p {
      margin: 0;
      font-size: 11.5px;
      line-height: 1.55;
      color: var(--tw-sub);
    }
    code {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: 11px;
      background: rgba(148, 163, 184, 0.18);
      padding: 1px 5px;
      border-radius: 5px;
      color: var(--color-palette-334155);
    }
  }
  &__row {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }
  &__label {
    font-size: 12px;
    font-weight: 600;
    color: var(--color-palette-334155);
  }
  &__note {
    color: var(--color-palette-1d4ed8) !important;
    font-weight: 600;
  }
  &__tip {
    color: var(--color-palette-a16207) !important;
  }
  &__diag {
    margin-top: 12px;
    padding: 12px;
    border-radius: 14px;
    background: var(--color-palette-f6f8fc);
    border: 1px solid rgba(148, 163, 184, 0.18);
    h4 {
      margin: 0 0 8px;
      display: flex;
      align-items: center;
      gap: 6px;
      font-size: 13px;
      font-weight: 650;
      color: var(--color-palette-334155);
    }
  }
  &__stats {
    display: flex;
    flex-wrap: wrap;
    gap: 6px 14px;
    margin-bottom: 10px;
    font-size: 11.5px;
    color: var(--tw-sub);
    b {
      color: var(--tw-ink);
      font-weight: 650;
      margin-left: 3px;
    }
  }
  &__diags {
    list-style: none;
    margin: 10px 0 0;
    padding: 0;
    display: flex;
    flex-direction: column;
    gap: 4px;
    max-height: 160px;
    overflow-y: auto;
    font-size: 11.5px;
    li {
      display: flex;
      align-items: baseline;
      gap: 6px;
      line-height: 1.5;
      color: var(--color-palette-526071);
      b {
        font-size: 10px;
        letter-spacing: 0.02em;
      }
      code {
        font-size: 10.5px;
        color: var(--color-palette-64748b);
      }
      &.is-error b {
        color: var(--color-palette-dc2626);
      }
      &.is-warn b {
        color: var(--color-palette-d97706);
      }
      &.is-info b {
        color: var(--color-palette-2563eb);
      }
    }
  }
}

.tw-primary-btn {
  height: 34px;
  padding: 0 14px;
  border: none;
  border-radius: 11px;
  background: linear-gradient(135deg, var(--color-palette-2f7cf6), var(--color-palette-5aa0ff));
  color: var(--color-palette-ffffff);
  font-size: 12.5px;
  font-weight: 650;
  cursor: pointer;
  transition: filter 0.16s, transform 0.1s;
  &:hover:not(:disabled) {
    filter: brightness(1.06);
  }
  &:active:not(:disabled) {
    transform: translateY(1px);
  }
  &:disabled {
    opacity: 0.45;
    cursor: default;
  }
  &:focus-visible {
    outline: 2px solid var(--color-palette-2f7cf6);
    outline-offset: 2px;
  }
}

.tw-ghost-btn {
  height: 34px;
  padding: 0 12px;
  border-radius: 11px;
  border: 1px solid rgba(148, 163, 184, 0.34);
  background: var(--color-palette-ffffff);
  color: var(--color-palette-475569);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  &:hover {
    background: var(--color-palette-f1f5fb);
    color: var(--color-palette-1f2a3d);
  }
  &:focus-visible {
    outline: 2px solid var(--color-palette-2f7cf6);
    outline-offset: 1px;
  }
}

.twin-file {
  display: flex;
  align-items: center;
  height: 34px;
  padding: 0 10px;
  border-radius: 10px;
  border: 1px dashed rgba(100, 116, 139, 0.4);
  background: var(--color-palette-ffffff);
  color: var(--color-palette-526071);
  font-size: 12px;
  cursor: pointer;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  &:hover {
    border-color: var(--color-palette-2f7cf6);
    color: var(--color-palette-2f7cf6);
  }
  input {
    display: none;
  }
}

.twin-select {
  height: 32px;
  padding: 0 8px;
  border-radius: 9px;
  border: 1px solid rgba(148, 163, 184, 0.34);
  background: var(--color-palette-ffffff);
  color: var(--color-palette-334155);
  font-size: 12px;
  outline: none;
  &:focus-visible {
    border-color: var(--color-palette-2f7cf6);
    box-shadow: 0 0 0 2px rgba(47, 124, 246, 0.2);
  }
}

/* ===== 加载 / 错误遮罩 ===== */
.twin-overlay {
  position: absolute;
  inset: 0;
  z-index: 50;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  background: rgba(240, 244, 249, 0.72);
  backdrop-filter: blur(6px);
  color: var(--color-palette-4b5a6f);
  font-size: 13px;
  p {
    margin: 0;
  }
  &--error {
    color: var(--color-palette-4b5a6f);
    padding: 20px;
    text-align: center;
  }
  &__title {
    font-size: 15px;
    font-weight: 700;
    color: var(--color-palette-1f2a3d);
  }
  &__desc {
    max-width: 360px;
    line-height: 1.5;
    color: var(--tw-sub);
  }
}

.twin-spinner {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  border: 3px solid rgba(47, 124, 246, 0.2);
  border-top-color: var(--color-palette-2f7cf6);
  animation: twin-spin 0.8s linear infinite;
}

@keyframes twin-spin {
  to {
    transform: rotate(360deg);
  }
}

/* ===== 响应式 ===== */
@media (max-width: 1080px) {
  .twin-brand__text small {
    display: none;
  }
  .twin-chip {
    display: none;
  }
  .twin-tool span {
    display: none;
  }
  .twin-tool {
    padding: 0 9px;
  }
}

@media (max-width: 820px) {
  .twin-top {
    grid-template-columns: minmax(0, 1fr) auto;
    grid-template-rows: auto auto;
  }
  .twin-modules {
    grid-column: 1 / -1;
    grid-row: 2;
    justify-self: center;
  }
  .twin-rail {
    top: auto;
    bottom: 76px;
    left: 8px;
    right: 8px;
    flex-direction: row;
    padding: 5px;
    border-radius: 16px;
    overflow-x: auto;
    overflow-y: hidden;
  }
  .twin-rail__btn {
    width: 50px;
  }
  .twin-list {
    left: 8px;
    right: 8px;
    top: auto;
    bottom: 142px;
    width: auto;
    max-height: 42vh;
  }
  .twin-right {
    top: 128px;
    right: 8px;
    max-height: calc(100% - 300px);
  }
  .twin-hint {
    display: none;
  }
  .twin-model__grid {
    grid-template-columns: 1fr;
  }
  .twin-modal {
    padding: 16px 10px;
  }
}

@media (max-width: 520px) {
  .twin-brand {
    padding-right: 8px;
  }
  .twin-brand__text b {
    max-width: 96px;
  }
  .twin-modules__btn {
    padding: 0 10px;
    font-size: 12px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .twin-spinner {
    animation-duration: 2.4s;
  }
}

/* ===== 场景风格切换（场景弹窗） ===== */
.twin-seg {
  display: inline-flex;
  gap: 4px;
  padding: 4px;
  margin: 10px 0 8px;
  border-radius: 12px;
  background: rgba(148, 163, 184, 0.14);
  border: 1px solid rgba(148, 163, 184, 0.22);
}
.twin-seg__btn {
  min-width: 84px;
  padding: 7px 14px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--color-palette-475569);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease, box-shadow 0.16s ease;
}
.twin-seg__btn:hover {
  color: var(--color-palette-1f2a3d);
  background: rgba(255, 255, 255, 0.6);
}
.twin-seg__btn.is-active {
  background: var(--color-palette-ffffff);
  color: var(--color-palette-1d4ed8);
  box-shadow: 0 2px 8px rgba(47, 124, 246, 0.18);
}
.twin-scene .twin-model__card p {
  line-height: 1.6;
}
</style>