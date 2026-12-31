/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  deleteFloorplan,
  getDesignerData,
  saveFloorplan,
  type DesignerFloorplan,
  type DesignerItem,
  type DesignerRoom,
  type DesignerWall,
  type PlanDesignerVO
} from '@/api/saas/plan/designer'
import { POINT_TYPES } from './constants'
import { usePointIconMap } from './usePointIconMap'
import { polygonAreaPx, toSquareMeters } from './canvasMath'

export type DesignerState = ReturnType<typeof useDesigner>

/**
 * 设计器状态（页面数据的唯一来源）
 *
 * 分工：
 *   - 本文件：状态、派生数据、加载、选中、户型图维护；
 *   - useDesignerEdit.ts：点位/房间的写操作（拖拽落库、放置、删除、批量保存）。
 * 两份加起来才是一套，但拆开后各自都在 400 行以内，改哪半边都不牵动另一半。
 */
export function useDesigner() {
  const route = useRoute()
  const router = useRouter()
  const message = useMessage()

  const planId = computed(() => String(route.query.id || ''))
  const loading = ref(true)
  const data = ref<PlanDesignerVO | null>(null)
  const activeFloorplanId = ref<any>(null)
  /** 缩放在页面级：重新拉数据（增删房间）不能把用户调好的视角重置掉 */
  const zoom = ref(1)
  const pan = ref({ x: 0, y: 0 })
  const selection = reactive<{ type: string | null; id: any }>({ type: null, id: null })
  const mode = ref('view')
  const pointType = ref(1)
  const creating = ref(false)
  const dirty = ref(false)
  const saving = ref(false)
  const rotationDraft = ref(0)
  const canvasRef = ref<any>()

  // 图标库在这里也初始化一份：拖放产品时要「按产品名匹配图标」，
  // 这一步发生在落点之前，拿不到画布里的那份缓存
  const { matchByName: matchIconByProductName } = usePointIconMap()

  // ==================== 派生数据 ====================
  const activeFloorplan = computed<DesignerFloorplan | null>(
    () => (data.value?.floorplans || []).find((f) => String(f.id) === String(activeFloorplanId.value)) || null
  )
  const activeRooms = computed<DesignerRoom[]>(() => activeFloorplan.value?.rooms || [])

  /**
   * 当前户型图的墙段
   *
   * 后端一次性返回全方案的墙（切换楼层不用再请求），这里按 floorplanId 过滤。
   * 没有 floorplanId 的墙属于脏数据（建墙时必传），直接丢弃而不是画到所有楼层上。
   */
  /**
   * 是否「全部楼层」模式
   *
   * ALL 的语义是「各层墙段叠在同一张底图上」而不是「多层底图上下堆叠」：
   * 一个画布只有一张底图，堆底图会互相遮挡；叠墙段能一眼看出全屋墙体分布，
   * 其他层用半透明区分（半透明逻辑在画布里，看 floorplanId 是否等于当前层）。
   */
  const showAllFloors = ref(false)

  const activeWalls = computed<DesignerWall[]>(() => {
    const fpId = activeFloorplanId.value
    const all = data.value?.walls || []
    return showAllFloors.value
      ? all
      : all.filter((w: DesignerWall) => !fpId || String(w.floorplanId) === String(fpId))
  })
  const activeItems = computed<DesignerItem[]>(() => activeFloorplan.value?.items || [])

  /** 待放置：明细已存在但还没有坐标的点位（拖上去只补坐标，不新建明细） */
  const pendingItems = computed(() => activeItems.value.filter((it) => it.posX == null || it.posY == null))

  const selectedRoom = computed<DesignerRoom | null>(() =>
    selection.type === 'room'
      ? activeRooms.value.find((r) => String(r.id) === String(selection.id)) || null
      : null
  )

  const selectedItem = computed<DesignerItem | null>(() => {
    if (selection.type !== 'item') {
      return null
    }
    const all = (data.value?.floorplans || []).flatMap((f) => f.items)
    return all.find((it) => String(it.id) === String(selection.id)) || null
  })

  /** 按 id 在全方案点位中查找（放置已有明细补坐标时用） */
  const selectedItemValueById = (id: any): DesignerItem | null => {
    const all = (data.value?.floorplans || []).flatMap((f) => f.items)
    return all.find((it) => String(it.id) === String(id)) || null
  }

  /**
   * 选中的墙段
   *
   * 墙走和房间/点位同一套 selection，好处是「同时只有一个东西被选中」这条不变式不用额外维护；
   * 从 activeWalls 里找而不是从 data.walls 里找，是为了切楼层后自动失效
   * （否则在二层点过的墙，切到一层属性面板还显示着它，改的却是一层的图）。
   */
  const selectedWall = computed<DesignerWall | null>(() =>
    selection.type === 'wall'
      ? activeWalls.value.find((w) => String(w.id) === String(selection.id)) || null
      : null
  )

  /** 还没挂到任何户型图上的房间（PlanEditor 建的房间天然是这种，设计器里要能把它们"放上图层"） */
  const unplacedRooms = computed<DesignerRoom[]>(() => data.value?.unplacedRooms || [])

  const roomCount = computed(() => (data.value?.floorplans || []).reduce((s, f) => s + f.rooms.length, 0))
  const itemCount = computed(() => (data.value?.floorplans || []).reduce((s, f) => s + f.items.length, 0))

  const typeStats = computed(() =>
    POINT_TYPES.map((t) => ({
      ...t,
      count: (data.value?.floorplans || []).reduce(
        (s, f) => s + f.items.filter((it) => (it.pointType || 8) === t.value).length,
        0
      )
    })).filter((t) => t.count > 0)
  )

  /** 当前房间轮廓按比例尺换算出的面积（比例尺未标定时为 null） */
  const suggestedArea = computed(() => {
    const room = selectedRoom.value
    if (!room) {
      return null
    }
    const px =
      (room.shapeType ?? 1) === 1
        ? Math.abs(Number(room.rectW) || 0) * Math.abs(Number(room.rectH) || 0)
        : polygonAreaPx(room.polygon || [])
    return toSquareMeters(px, activeFloorplan.value?.scaleRatio)
  })

  watch(selectedItem, (item) => {
    rotationDraft.value = Number(item?.rotation) || 0
  })

  // ==================== 加载 ====================
  const load = async (refit = false) => {
    if (!planId.value) {
      message.warning('缺少方案 id，请从方案列表点「设计」进入')
      loading.value = false
      return
    }
    loading.value = true
    try {
      data.value = await getDesignerData(planId.value)
      const list = data.value.floorplans || []
      if (!list.some((f) => String(f.id) === String(activeFloorplanId.value))) {
        activeFloorplanId.value = list[0]?.id ?? null
      }
      await nextTick()
      if (refit) {
        canvasRef.value?.fit()
      }
    } catch (err: any) {
      message.error(err?.message || '加载方案数据失败')
    } finally {
      loading.value = false
    }
  }

  // ==================== 选中 / 模式 ====================
  const select = (v: { type: string; id: any }) => {
    selection.type = v.type
    selection.id = v.id
    creating.value = false
    mode.value = 'view'
  }

  const clearSelect = () => {
    selection.type = null
    selection.id = null
  }

  const startCreate = () => {
    creating.value = true
    clearSelect()
  }

  const cancelCreate = () => {
    creating.value = false
    mode.value = 'view'
  }

  /** 画布按 Esc 或点了「取消绘制」 */
  const exitDraw = () => {
    mode.value = 'view'
  }

  // ==================== 户型图 ====================
  const switchFloorplan = (id: any) => {
    activeFloorplanId.value = id
    showAllFloors.value = false
    clearSelect()
    nextTick(() => canvasRef.value?.fit())
  }

  /** 右侧楼层标签切换：不重新 fit，保持用户刚调好的视角（切层最烦的就是视角被重置） */
  const pickFloor = (id: any) => {
    activeFloorplanId.value = id
    showAllFloors.value = false
    clearSelect()
  }

  const pickAllFloors = () => {
    showAllFloors.value = true
    clearSelect()
  }

  const addFloorplan = async (payload: any) => {
    try {
      const id = await saveFloorplan({ ...payload, planId: planId.value })
      await load()
      activeFloorplanId.value = id
      await nextTick()
      canvasRef.value?.fit()
    } catch (err: any) {
      message.error(err?.message || '添加户型图失败')
    }
  }

  const removeFloorplan = async (id: any) => {
    const fp = (data.value?.floorplans || []).find((f) => String(f.id) === String(id))
    if (!fp) {
      return
    }
    try {
      await message.delConfirm(`确定删除「${fp.name || '该户型图'}」吗？图上还有房间时不允许删除。`)
    } catch {
      return
    }
    try {
      await deleteFloorplan(id)
      clearSelect()
      activeFloorplanId.value = null
      await load(true)
    } catch (err: any) {
      message.error(err?.message || '删除失败')
    }
  }

  /** 底图加载完才知道原图尺寸：入库一次，否则下次打开会按 1200×800 渲染，点位整体偏移 */
  const imageLoaded = async (size: { width: number; height: number }) => {
    const fp = activeFloorplan.value
    if (!fp || (fp.imageWidth && fp.imageHeight)) {
      return
    }
    fp.imageWidth = size.width
    fp.imageHeight = size.height
    // 只传后端认识的字段 —— fp 里还有 rooms/items，多传会依赖 Jackson 的宽松配置
    try {
      await saveFloorplan({
        id: fp.id,
        planId: planId.value,
        name: fp.name,
        imageUrl: fp.imageUrl,
        imageWidth: size.width,
        imageHeight: size.height,
        scaleRatio: fp.scaleRatio,
        floorIndex: fp.floorIndex,
        sort: fp.sort
      })
    } catch (err) {
      console.warn('[designer][原图尺寸入库失败]', err)
    }
  }

  const back = () => router.back()

  return {
    planId,
    loading,
    data,
    activeFloorplanId,
    zoom,
    pan,
    selection,
    mode,
    pointType,
    creating,
    dirty,
    saving,
    rotationDraft,
    canvasRef,
    activeFloorplan,
    activeRooms,
    activeWalls,
    activeItems,
    pendingItems,
    selectedRoom,
    selectedItem,
    selectedItemValueById,
    selectedWall,
    unplacedRooms,
    roomCount,
    itemCount,
    typeStats,
    suggestedArea,
    load,
    select,
    clearSelect,
    startCreate,
    cancelCreate,
    exitDraw,
    switchFloorplan,
    showAllFloors,
    pickFloor,
    pickAllFloors,
    addFloorplan,
    removeFloorplan,
    imageLoaded,
    matchIconByProductName,
    back
  }
}
