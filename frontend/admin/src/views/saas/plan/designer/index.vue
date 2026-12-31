<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    没有方案 id 时不要渲染画布。
    从侧边栏「方案设计器」直接进来，界面会显示成「未命名方案 + 0 房间」——
    看起来像一个正常的空方案，实际 planId 是空的。用户会继续点保存/演示/新建房间，
    每个动作都在 useDesigner/useDesignerEdit 里各自弹一条「缺少方案 id」的 toast。
    现在整页替换成引导，只留「去方案列表」一个动作，不给任何会失败的按钮。
  -->
  <PlanRequiredGuide v-if="!planId" subject="方案设计器" entry-name="设计器 / 继续设计" />

  <div v-else class="designer-page" v-loading="loading">
    <DesignerToolbar
      :plan-name="data?.planName"
      :plan-no="data?.planNo"
      :customer-name="data?.customerName"
      :plan-id="planId"
      :floorplans="data?.floorplans || []"
      :active-floorplan-id="activeFloorplanId"
      :zoom="zoom"
      :dirty="dirty"
      :saving="status === 'saving'"
      :can-undo="history.canUndo.value"
      :can-redo="history.canRedo.value"
      :save-status="status"
      :save-status-text="saveStatusText"
      :mode="mode"
      :analysis-active="analysisOpen"
      v-model:wall-material="wallMaterial"
      v-model:wall-thickness="wallThickness"
      @floorplan-change="switchFloorplan"
      @zoom-in="canvasRef?.zoomBy(1.2)"
      @zoom-out="canvasRef?.zoomBy(1 / 1.2)"
      @fit="canvasRef?.fit()"
      @save="onSaveClick"
      @undo="undo"
      @redo="redo"
      @back="back"
      @add-floorplan="addFloorplan"
      @delete-floorplan="removeFloorplan"
      @toggle-wall-mode="toggleWallMode"
      @start-calibrate="startCalibrate"
      @open-viewer="openViewer"
      @open-deck="openDeck"
      @toggle-analysis="toggleAnalysis"
      @toggle-dimension="toggleDimension"
      @open-shortcuts="shortcutOpen = true"
      @open-3d-section="open3dSection"
    />

    <div class="designer-body">
      <PointPalette v-model:pointType="pointType" :pending-items="pendingItems" />

      <div class="canvas-wrap">
        <DesignerCanvas
          ref="canvasRef"
          :floorplan="activeFloorplan"
          :rooms="activeRooms"
          :items="activeItems"
          :walls="activeWalls"
          :wall-preview="wallPreview"
          :wall-anchor-point="wallAnchorPoint"
          :wall-material="wallMaterial"
          :wall-thickness="wallThickness"
          :current-floorplan-id="activeFloorplanId"
          :heatmap="heatmapData"
          :dimensions="dimensions"
          :disabled-ids="disabledIds"
          :scale-ratio="activeFloorplan?.scaleRatio"
          @select-wall="selectWall"
          :selected-type="selection.type"
          :selected-id="selection.id"
          :mode="mode"
          v-model:zoom="zoom"
          v-model:pan="pan"
          @select="select"
          @clear-select="clearSelect"
          @drop-point="dropPoint"
          @move-item="moveItem"
          @move-room="moveRoom"
          @shape-done="shapeDone"
          @calibrate-done="edit.calibrateDone"
          @wall-segment="onWallSegment"
          @cancel-draw="exitDraw"
          @image-loaded="imageLoaded"
          @dimension-add="onDimensionAdd"
          @dimension-select="onDimensionSelect"
          @dimension-delete="onDimensionDelete"
          @place-ap="onPlaceAp"
        />

        <!-- 楼层切换器：竖排 3F/2F/1F/B1/ALL，比顶部下拉少一次点击且能一眼看到有几层 -->
        <FloorSwitcher
          :floorplans="data?.floorplans || []"
          :active-id="activeFloorplanId"
          :show-all="showAllFloors"
          @pick="pickFloor"
          @pick-all="pickAllFloors"
        />
      </div>

      <DesignerInspector
        :selected-item="selectedItem"
        :selected-room="selectedRoom"
        :selected-wall="selectedWall"
        :creating="creating"
        :mode="mode"
        :suggested-area="suggestedArea"
        :room-count="roomCount"
        :item-count="itemCount"
        :pending-count="pendingItems.length"
        :unplaced-rooms="unplacedRooms"
        :type-stats="typeStats"
        :room-name="itemRoomName"
        :item-domain="selectedItem?.deviceDomain"
        v-model:rotation="rotationDraft"
        @rotation-change="rotationChange"
        @room-save="roomSave"
        @room-draw="roomDraw"
        @delete-room="removeRoom"
        @delete-item="removeItem"
        @style-applied="loadWrapped"
        @render-applied="loadWrapped"
        @imported="loadWrapped"
        @bind-device="bindDevice"
        @item-style="saveStyle"
        @device-changed="refreshDevices"
        @cancel-create="cancelCreate"
        @start-create="startCreate"
        @attach-room="attachRoom"
        @wall-update="onWallUpdate"
        @wall-delete="onWallDelete"
        @opening-add="onOpeningAdd"
        @opening-toggle="onOpeningToggle"
        @opening-delete="onOpeningDelete"
        @item-params="onItemParams"
        @room-type="onRoomType"
      />

      <AnalysisPanel
        v-if="analysisOpen"
        class="analysis-dock"
        :plan-id="planId"
        :plan-name="data?.planName"
        :active-floorplan-id="activeFloorplanId"
        :floorplan="activeFloorplan"
        :rooms="activeRooms"
        :walls="activeWalls"
        :items="activeItems"
        :analysis="data?.analysis"
        :overlay-kind="overlayKind"
        @overlay-toggle="onOverlayToggle"
        @heatmap="onHeatmap"
        @add-ap="enterPlaceAp"
        @circuits-change="onCircuitsChange"
        @disabled-change="onDisabledChange"
        @close="analysisOpen = false"
      />
    </div>
  </div>

  <ShortcutPanel v-model="shortcutOpen" @close="shortcutOpen = false" />

  <!-- 409 版本冲突：停止自动保存，由用户选择加载最新版本 / 保留本地覆盖 / 暂不处理 -->
  <el-dialog
    v-model="conflictVisible"
    data-testid="conflict-dialog"
    title="版本冲突"
    width="480px"
    :close-on-click-modal="false"
    append-to-body
  >
    <p class="conflict-text">
      {{ conflictMessage }}
      <template v-if="conflictRevision != null">（服务器版本 {{ conflictRevision }}）</template>
    </p>
    <template #footer>
      <el-button @click="snapshot.resolveConflictDismiss()">暂不处理</el-button>
      <el-button @click="snapshot.resolveConflictOverride()">保留本地修改并覆盖</el-button>
      <el-button type="primary" @click="snapshot.resolveConflictLoadLatest()">加载最新版本</el-button>
    </template>
  </el-dialog>

  <!-- 本机草稿恢复：上次未保存完成，重新进入时选择恢复或丢弃 -->
  <el-dialog
    v-model="draftVisible"
    data-testid="draft-dialog"
    title="发现本机未保存的草稿"
    width="480px"
    :close-on-click-modal="false"
    append-to-body
  >
    <p class="conflict-text">
      发现本机未保存的草稿（保存于 {{ draftSavedAtText }}），是否恢复到画布？
    </p>
    <template #footer>
      <el-button @click="snapshot.discardDraft()">丢弃草稿</el-button>
      <el-button type="primary" @click="snapshot.restoreDraft()">恢复草稿</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
/**
 * 方案设计器（户型图 + 点位布置）
 *
 * 这个文件只做布局与事件转发：状态与派生数据在 useDesigner.ts，写操作在
 * useDesignerEdit.ts，历史 / 快照保存 / 本机草稿在 useDesignerHistory.ts 与
 * useDesignerSnapshot.ts，画布渲染在 DesignerCanvas.vue，指针交互在 useCanvasPointer.ts。
 *
 * 缩放/平移放在页面级状态而不是画布内部：切换楼层、增删房间后重新拉数据时
 * 视图不能被重置 —— 用户刚调好的视角，一存盘就跳回原点是最烦的体验。
 */
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter, onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import DesignerToolbar from './DesignerToolbar.vue'
import DesignerCanvas from './DesignerCanvas.vue'
import DesignerInspector from './DesignerInspector.vue'
import PointPalette from './PointPalette.vue'
import FloorSwitcher from './FloorSwitcher.vue'
import { bindItemDevice, saveItemStyle } from '@/api/saas/plan/designer'
import { getProductSimpleList } from '@/api/saas/product'
import PlanRequiredGuide from '../PlanRequiredGuide.vue'
import { openPlanDeck } from '../openPlanDeck'
import { useDesigner } from './useDesigner'
import { useDesignerHistory } from './useDesignerHistory'
import { useDesignerSnapshot } from './useDesignerSnapshot'
import { useDesignerEdit } from './useDesignerEdit'
import AnalysisPanel from './AnalysisPanel.vue'
import ShortcutPanel from './ShortcutPanel.vue'
import type { Circuit, DimensionAnnotation } from './analysis/types'
import {
  buildCircuitItems,
  buildIlluminanceInput,
  buildWifiInput
} from './analysis/adapters'
import { computeCircuits } from './analysis/circuits'
import { runIlluminance as runIlluminanceKernel, runWifi as runWifiKernel } from './analysis/client'

defineOptions({ name: 'SaasPlanDesigner' })

const designer = useDesigner()
const history = useDesignerHistory()
const snapshot = useDesignerSnapshot(designer, history)
const edit = useDesignerEdit(designer, history, snapshot)

const message = useMessage()
const router = useRouter()

// ==================== v1.0.13 专业分析面板状态 ====================
const analysisOpen = ref(false)
const shortcutOpen = ref(false)
/** 当前叠加到画布的热力类型；none = 不叠加 */
const overlayKind = ref<'none' | 'illuminance' | 'wifi'>('none')
/** 画布叠加层数据（内核结果 + 类型） */
const heatmapData = ref<{ kind: 'illuminance' | 'wifi'; result: any } | null>(null)
/** 断电/失效点位 id 列表（回路模拟断电后画布置灰） */
const disabledIds = ref<string[]>([])

/** 当前楼层的尺寸标注（从方案分析元数据读取） */
const dimensions = computed<DimensionAnnotation[]>(() => {
  const fp = String(activeFloorplanId.value ?? '')
  return data.value?.analysis?.dimensions?.[fp] || []
})

/** 确保方案分析元数据桶存在（circuits / dimensions） */
const ensureAnalysis = () => {
  if (!data.value) return
  if (!data.value.analysis) data.value.analysis = {}
  if (!data.value.analysis.circuits) data.value.analysis.circuits = {}
  if (!data.value.analysis.dimensions) data.value.analysis.dimensions = {}
}

/** 本地修改入历史栈 + 标记脏（统一走快照防抖落盘） */
const persistLocal = () => {
  history.push(data.value)
  snapshot.markDirty()
}

/**
 * 进入「标定比例尺」模式
 *
 * 进模式后画布光标变十字，用户拉一条线，松开时 calibrateDone 会弹出「这条线实际多少米」。
 * 直接填数字（原来的做法）用户不知道该填什么，结果就是面积永远空着、只能手填。
 */
const startCalibrate = () => {
  if (!activeFloorplanId.value) {
    message.warning('请先添加户型图，再标定比例尺')
    return
  }
  mode.value = 'calibrate'
  message.info('请在图上拉一条你知道实际长度的线（例如一堵 3.6 米的墙）')
}

const {
  loading,
  data,
  planId,
  activeFloorplanId,
  zoom,
  pan,
  selection,
  mode,
  pointType,
  creating,
  dirty,
  rotationDraft,
  canvasRef,
  activeFloorplan,
  activeRooms,
  activeWalls,
  activeItems,
  pendingItems,
  selectedRoom,
  selectedItem,
  selectedWall,
  unplacedRooms,
  roomCount,
  itemCount,
  typeStats,
  suggestedArea,
  load,
  switchFloorplan,
  showAllFloors,
  pickFloor,
  pickAllFloors,
  select,
  clearSelect,
  startCreate,
  cancelCreate,
  exitDraw,
  addFloorplan,
  removeFloorplan,
  imageLoaded,
  back
} = designer

const {
  conflictVisible,
  conflictMessage,
  conflictRevision,
  draftVisible,
  draftSavedAt,
  status,
  lastSavedAt
} = snapshot

const {
  attachRoom,
  dropPoint,
  moveItem,
  moveRoom,
  roomDraw,
  shapeDone,
  roomSave,
  removeRoom,
  removeItem,
  rotationChange,
  wallSegment,
  updateWall,
  removeSelectedWall,
  addOpening,
  toggleOpening,
  removeOpening
} = edit

// ==================== 加载（含版本同步 / 草稿检查） ====================

const loadWrapped = async (refit = false) => {
  await load(refit)
  snapshot.syncRevision()
  await snapshot.checkDraftAfterLoad()
}

/** 选中点位所在的房间名 */
const itemRoomName = computed(() => {
  const roomId = selectedItem.value?.roomId
  if (!roomId) {
    return ''
  }
  return activeRooms.value.find((r) => r.id === roomId)?.name || ''
})

/** 绑定 / 解绑真实设备；绑定后立刻重拉一次数据，让后端算好的 deviceVisual 生效 */
const bindDevice = async (deviceId: number | null) => {
  const item = selectedItem.value
  if (!item?.id) {
    return
  }
  await bindItemDevice(item.id, deviceId)
  await loadWrapped(false)
  ElMessage.success(deviceId ? '已关联设备' : '已取消关联')
}

/** 保存点位外观（图标 / 尺寸） */
const saveStyle = async (style: { iconKey?: string; pointSize?: number }) => {
  const item = selectedItem.value
  if (!item?.id) {
    return
  }
  try {
    await saveItemStyle(item.id, style.iconKey, style.pointSize)
    await loadWrapped(false)
  } catch (err: any) {
    ElMessage.error(err?.message || '图标/尺寸保存失败，请重试')
  }
}

/** 设备参数下发后刷新（不重拉整张图，保持选中） */
const refreshDevices = async () => {
  await loadWrapped(false)
}

// ==================== 撤销 / 重做 ====================

const undo = () => {
  if (!data.value) {
    return
  }
  const prev = history.undo(data.value)
  if (prev) {
    data.value = prev
    clearSelect()
    snapshot.markDirty()
  }
}

const redo = () => {
  if (!data.value) {
    return
  }
  const next = history.redo(data.value)
  if (next) {
    data.value = next
    clearSelect()
    snapshot.markDirty()
  }
}

// ==================== 保存状态展示 ====================

const clockText = (d: Date) =>
  d.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false })

const saveStatusText = computed(() => {
  switch (status.value) {
    case 'saved':
      return lastSavedAt.value ? `已保存 · ${clockText(lastSavedAt.value)}` : '已保存'
    case 'saving':
      return '保存中…'
    case 'dirty':
      return '有未保存修改'
    case 'conflict':
      return '版本冲突'
    case 'error':
      return '保存失败，稍后自动重试'
    case 'offline':
      return '离线，已存本机'
    default:
      return ''
  }
})

const draftSavedAtText = computed(() => {
  if (!draftSavedAt.value) {
    return ''
  }
  return new Date(draftSavedAt.value).toLocaleString('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  })
})

/** 工具栏「保存」按钮：立即触发一次快照保存 */
const onSaveClick = () => {
  void snapshot.saveNow()
}

// ==================== 快捷键 ====================

const nudgeSelected = (dx: number, dy: number): boolean => {
  const it = selectedItem.value
  if (it) {
    history.push(data.value)
    it.posX = Number(it.posX) + dx
    it.posY = Number(it.posY) + dy
    snapshot.markDirty()
    return true
  }
  const room = selectedRoom.value
  if (room) {
    history.push(data.value)
    if ((room.shapeType ?? 1) === 1) {
      room.rectX = Math.round((Number(room.rectX) || 0) + dx)
      room.rectY = Math.round((Number(room.rectY) || 0) + dy)
    } else {
      room.polygon = (room.polygon || []).map((p) => ({
        x: Math.round(Number(p.x) + dx),
        y: Math.round(Number(p.y) + dy)
      }))
    }
    snapshot.markDirty()
    return true
  }
  return false
}

const onKeydown = (e: KeyboardEvent) => {
  const target = e.target as HTMLElement
  const tag = target?.tagName?.toLowerCase()
  if (tag === 'input' || tag === 'textarea' || target?.isContentEditable) {
    return
  }
  const mod = e.metaKey || e.ctrlKey
  if (mod) {
    const key = e.key.toLowerCase()
    if (key === 'z' && !e.shiftKey) {
      e.preventDefault()
      undo()
      return
    }
    if ((key === 'z' && e.shiftKey) || key === 'y') {
      e.preventDefault()
      redo()
      return
    }
    // Ctrl/⌘ + 0 交给浏览器重置缩放，不抢
    return
  }

  // 快捷键：? 打开快捷键面板，Esc 关闭；D 标注，A 放 AP
  if (e.key === '?') {
    shortcutOpen.value = !shortcutOpen.value
    e.preventDefault()
    return
  }
  if (e.key === 'Escape') {
    shortcutOpen.value = false
    return
  }
  const lowerKey = e.key.toLowerCase()
  if (lowerKey === 'd') {
    toggleDimension()
    return
  }
  if (lowerKey === 'a') {
    enterPlaceAp()
    return
  }

  const step = e.shiftKey ? 10 : 1
  let dx = 0
  let dy = 0
  if (e.key === 'ArrowLeft') dx = -step
  else if (e.key === 'ArrowRight') dx = step
  else if (e.key === 'ArrowUp') dy = -step
  else if (e.key === 'ArrowDown') dy = step
  else if (e.key === '+' || e.key === '=') {
    canvasRef.value?.zoomBy(1.2)
    e.preventDefault()
    return
  } else if (e.key === '-') {
    canvasRef.value?.zoomBy(1 / 1.2)
    e.preventDefault()
    return
  } else if (e.key === '0') {
    canvasRef.value?.fit()
    e.preventDefault()
    return
  }
  if (dx !== 0 || dy !== 0) {
    if (nudgeSelected(dx, dy)) {
      e.preventDefault()
    }
  }
}

// ==================== 画墙 ====================

/** 新墙的材质与厚度（工具栏当前选择） */
const wallMaterial = ref('drywall')
const wallThickness = ref(6)

/** 预览线：锚点 → 鼠标，由画布内部状态驱动 */
const wallPreview = computed(() => {
  const anchor = canvasRef.value?.wallAnchor
  const cursor = canvasRef.value?.wallCursor
  if (!anchor || !cursor) {
    return null
  }
  return { x1: anchor.x, y1: anchor.y, x2: cursor.x, y2: cursor.y }
})

const wallAnchorPoint = computed(() => canvasRef.value?.wallAnchor || null)

const selectWall = (wall: any) => select({ type: 'wall', id: wall.id })

/** 退出画墙模式并清掉锚点（锚点在画布内部，模式切走后必须显式清） */
const stopWall = () => {
  canvasRef.value?.endWall()
  exitDraw()
}

const toggleWallMode = () => {
  if (mode.value === 'draw-wall') {
    stopWall()
    return
  }
  exitDraw()
  clearSelect()
  mode.value = 'draw-wall'
}

const onWallSegment = (seg: { x1: number; y1: number; x2: number; y2: number }) => {
  wallSegment(seg, wallMaterial.value, wallThickness.value)
}

const onWallUpdate = (patch: any) => updateWall(selectedWall.value, patch)
const onWallDelete = () => removeSelectedWall(selectedWall.value)
const onOpeningAdd = (t: 1 | 2 | 3) => addOpening(selectedWall.value, t)
const onOpeningToggle = (op: any) => toggleOpening(selectedWall.value, op)
const onOpeningDelete = (op: any) => removeOpening(selectedWall.value, op)

/** 打开演示视图（同一份数据，只读 + 就地控） */
const openViewer = () => {
  const id = String(data.value?.planId || '')
  if (!id) {
    ElMessage.warning('缺少方案 id')
    return
  }
  router.push({ path: '/plan/viewer', query: { id } })
}

/** 打开 HTML 演示册：自动取/建分享 token 后新窗口打开 */
const openDeck = () => openPlanDeck(data.value?.planId || planId.value)

// ==================== 专业分析 / 标注 / AP 点位交互 ====================

const toggleAnalysis = () => {
  analysisOpen.value = !analysisOpen.value
}

/** 尺寸标注模式：两点落一条标注；再点一次退出 */
const toggleDimension = () => {
  if (mode.value === 'draw-dimension') {
    exitDraw()
    return
  }
  exitDraw()
  clearSelect()
  mode.value = 'draw-dimension'
}

/** 3D 剖切视图：直达孪生场景并开启剖切 */
const open3dSection = () => {
  const id = String(data.value?.planId || planId.value || '')
  if (!id) {
    ElMessage.warning('缺少方案 id')
    return
  }
  router.push({ path: '/plan/viewer', query: { id, view: 'twin', section: '1' } })
}

/** 进入放置 AP 模式：画布点击即落点一个 AP 点位 */
const enterPlaceAp = () => {
  exitDraw()
  clearSelect()
  mode.value = 'place-ap'
}

const onPlaceAp = async (p: { x: number; y: number }) => {
  // plan_item.product_id 非空：AP 点位必须挂靠产品库里的 AP / 无线网关类产品，
  // 这里按名称/型号自动挑选，找不到时明确提示而不是发出一个注定失败的 productId=null 请求。
  let apProduct: any = null
  try {
    const list: any[] = (await getProductSimpleList({ limit: 200 })) || []
    apProduct =
      list.find((x) => /AP|无线|路由|网关|WiFi|Wi-Fi/i.test(`${x.name || ''} ${x.model || ''}`)) || null
  } catch {
    apProduct = null
  }
  if (!apProduct) {
    message.warning('产品库没有 AP / 无线网关类产品，请先在产品库新增后再放置 AP')
    exitDraw()
    return
  }
  await dropPoint({
    x: p.x,
    y: p.y,
    payload: {
      kind: 'product',
      productId: apProduct.id,
      pointType: 9,
      productName: apProduct.name
    }
  })
  exitDraw()
}

/** 点位专业参数覆盖（照度 / WiFi）；空对象 = 清空覆盖 */
const onItemParams = (params: Record<string, any>) => {
  const it = selectedItem.value
  if (!it) return
  persistLocal()
  it.params = Object.keys(params).length ? { ...(it.params || {}), ...params } : null
}

/** 房间功能类型；空串 = 清空手动类型，回到按房间名自动匹配 */
const onRoomType = (key: string) => {
  const room = selectedRoom.value
  if (!room) return
  persistLocal()
  room.roomType = key || ''
}

const onDimensionAdd = (seg: { x1: number; y1: number; x2: number; y2: number }) => {
  ensureAnalysis()
  const fp = String(activeFloorplanId.value ?? '')
  const bucket = data.value!.analysis!.dimensions!
  const list = bucket[fp] || []
  persistLocal()
  bucket[fp] = [
    ...list,
    { id: `dim-${Date.now()}-${Math.round(Math.random() * 1e4)}`, ...seg }
  ]
}

const onDimensionSelect = (dim: DimensionAnnotation) => {
  select({ type: 'dimension', id: dim.id })
}

const onDimensionDelete = (dim: DimensionAnnotation) => {
  ensureAnalysis()
  const fp = String(activeFloorplanId.value ?? '')
  const bucket = data.value!.analysis!.dimensions!
  persistLocal()
  bucket[fp] = (bucket[fp] || []).filter((d) => d.id !== dim.id)
}

const onOverlayToggle = (kind: 'none' | 'illuminance' | 'wifi') => {
  overlayKind.value = kind
  if (kind === 'none') {
    heatmapData.value = null
  }
}

/** 分析面板回传内核结果，叠加到画布 */
const onHeatmap = (v: { kind: 'illuminance' | 'wifi'; result: any }) => {
  heatmapData.value = v
}

/** 回路变更落盘（分析元数据 circuits 桶） */
const onCircuitsChange = (circuits: Circuit[]) => {
  ensureAnalysis()
  const fp = String(activeFloorplanId.value ?? '')
  persistLocal()
  data.value!.analysis!.circuits![fp] = circuits
}

/** 回路模拟断电：对应点位在画布置灰 */
const onDisabledChange = (ids: string[]) => {
  disabledIds.value = ids
}

/** 切楼层：清理临时叠加 / 断电状态（回路与标注按楼层持久化，不清桶） */
watch(activeFloorplanId, () => {
  overlayKind.value = 'none'
  heatmapData.value = null
  disabledIds.value = []
})

// ==================== 离页保护 ====================

const onBeforeUnload = (e: BeforeUnloadEvent) => {
  if (dirty.value) {
    e.preventDefault()
    e.returnValue = ''
  }
}

onBeforeRouteLeave(async () => {
  if (!dirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm('有未保存的修改，确定离开吗？', '离开设计器', {
      type: 'warning',
      confirmButtonText: '离开',
      cancelButtonText: '继续编辑'
    })
  } catch {
    return false
  }
  // 离开前把当前内容落一份本机草稿，避免刷新 / 误关后丢失
  await snapshot.flushDraft()
  return true
})

onMounted(() => {
  loadWrapped(true)
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('beforeunload', onBeforeUnload)
  // 供真实 Chrome 性能 / 确定性验收：把内核入口挂到全局，测试脚本可直接调用
  ;(window as any).__ossPlanAnalysis = {
    runIlluminance: (input: any) => runIlluminanceKernel(input),
    runWifi: (input: any) => runWifiKernel(input),
    computeCircuits: (items: any, opts?: any) => computeCircuits(items, opts),
    buildIlluminanceInput: (fp: any, rooms: any, walls: any, items: any, options?: any) =>
      buildIlluminanceInput(fp, rooms, walls, items, options),
    buildWifiInput: (fp: any, rooms: any, walls: any, items: any, options?: any) =>
      buildWifiInput(fp, rooms, walls, items, options),
    buildCircuitItems: (items: any, rooms?: any) => buildCircuitItems(items, rooms)
  }
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('beforeunload', onBeforeUnload)
  delete (window as any).__ossPlanAnalysis
})
</script>

<style lang="scss" scoped>
.designer-page {
  display: flex;
  flex-direction: column;
  /* 高度必须扣掉「框架顶栏 85px + 内容区上下 padding 20px」= 105px。
     原来写 84px 是凭感觉估的，实测少扣 21px。
     顶栏是固定高度（不随视口变化），所以这个 105 在各分辨率下都成立。 */
  height: calc(100vh - 105px);
  max-height: calc(100vh - 105px);
  overflow: hidden;
  background: var(--surface-subtle);
}

.designer-body {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.designer-body > :first-child {
  flex-shrink: 0;
  overflow: hidden;
  min-height: 0;
}

.designer-body > :last-child {
  flex-shrink: 0;
  min-height: 0;
}

.canvas-wrap {
  position: relative;
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}

.conflict-text {
  margin: 0;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-regular);
}

/* ============ 窄屏适配（手机 / 竖屏平板） ============ */
@media (max-width: 900px) {
  .designer-body > :last-child {
    display: none;
  }

  .point-palette {
    width: 168px;
    min-width: 168px;
    max-width: 168px;
    padding: 8px;
  }

  .canvas-wrap {
    flex: 1;
    min-width: 120px;
  }
}

@media (max-width: 640px) {
  .point-palette {
    width: 148px;
    min-width: 148px;
    max-width: 148px;
  }
}
</style>
