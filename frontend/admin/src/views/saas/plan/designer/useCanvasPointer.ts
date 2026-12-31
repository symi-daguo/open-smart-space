/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { clampZoom, normalizeRect, panForZoomAnchor, roundCoord, screenToImage, type Pan } from './canvasMath'

/**
 * 画布指针交互（平移 / 缩放 / 拖动点位 / 拖动房间 / 绘制轮廓 / 接收拖放）
 *
 * 为什么单独抽成 composable：这些逻辑全是"状态机 + 坐标换算"，
 * 和渲染完全无关，抽出来以后画布组件只剩模板，改交互不必碰模板，反之亦然。
 *
 * 坐标换算只在这里做一次（toImage），组件里任何地方都不允许自己乘除 zoom ——
 * 一旦有第二处换算，缩放后必然出现"点位和轮廓对不上"的问题。
 */

export interface CanvasPointerHooks {
  /** 取视口元素（相对坐标的原点） */
  viewport: () => HTMLElement | undefined
  /** 底图原图尺寸，用于「适应窗口」 */
  imageSize: () => { width: number; height: number }
  pan: () => Pan
  zoom: () => number
  mode: () => string
  setPan: (p: Pan) => void
  setZoom: (z: number) => void
  selectRoom: (room: any) => void
  selectItem: (item: any) => void
  clearSelect: () => void
  commitItem: (item: any, x: number, y: number) => void
  commitRoom: (room: any, dx: number, dy: number) => void
  shapeDone: (shape: any) => void
  cancelDraw: () => void
  dropPoint: (x: number, y: number, payload: any) => void
  /** 已有墙段，画墙时用来吸附端点 */
  walls: () => any[]
  /** 落一段墙（两点已是图像坐标且已吸附） */
  wallSegment: (seg: { x1: number; y1: number; x2: number; y2: number }) => void
  /**
   * 标定比例尺：在画布上拉一条线，回调给出这条线的像素长度（图像坐标）。
   * 页面拿到后再问用户「实际多少米」，算出 scaleRatio = 像素 / 米。
   */
  calibrateDone: (pixelLen: number) => void
  /** 尺寸标注：两点落一条标注（图像坐标） */
  addDimension: (seg: { x1: number; y1: number; x2: number; y2: number }) => void
  /** place-ap 模式：点击落点一个 AP 点位 */
  placeAp: (x: number, y: number) => void
}

export function useCanvasPointer(hooks: CanvasPointerHooks) {
  const num = (v: any) => (v == null || v === '' ? 0 : Number(v))

  const panDrag = ref<{ sx: number; sy: number; px: number; py: number } | null>(null)
  const itemDrag = ref<{
    item: any
    x: number
    y: number
    ox: number
    oy: number
    /** 按下时的屏幕坐标：用来算真实位移，避免手抖产生写库 */
    sx: number
    sy: number
    /** 是否已越过最小拖动阈值（越过之前不跟手，点位不会抖） */
    moved: boolean
  } | null>(null)
  const roomDrag = ref<{ room: any; ix: number; iy: number; dx: number; dy: number } | null>(null)
  const rectDrag = ref<{ startX: number; startY: number } | null>(null)
  /** 画墙时的当前锚点（下一段的起点）；null = 还没落第一点 */
  const wallAnchor = ref<{ x: number; y: number } | null>(null)
  /** 画墙时的鼠标位置（预览线终点） */
  const wallCursor = ref<{ x: number; y: number } | null>(null)
  const draftRect = ref<{ x: number; y: number; w: number; h: number } | null>(null)
  /** 标定比例尺时正在拉的线（图像坐标），渲染成一条虚线 */
  const calibDrag = ref<{ startX: number; startY: number } | null>(null)
  const calibLine = ref<{ x1: number; y1: number; x2: number; y2: number } | null>(null)
  const draftPoints = ref<{ x: number; y: number }[]>([])
  const cursor = ref<{ x: number; y: number } | null>(null)
  /** 尺寸标注：第一点（锚点）；null = 还没落第一点 */
  const dimAnchor = ref<{ x: number; y: number } | null>(null)
  /** 尺寸标注：当前鼠标位置（预览线终点） */
  const dimCursor = ref<{ x: number; y: number } | null>(null)

  /** 屏幕（clientX/Y）→ 图片坐标：先减去 viewport 左上角，再走 canvasMath 的逆变换 */
  const toImage = (clientX: number, clientY: number) => {
    const el = hooks.viewport()
    if (!el) {
      return { x: 0, y: 0 }
    }
    const rect = el.getBoundingClientRect()
    return screenToImage(clientX - rect.left, clientY - rect.top, hooks.pan(), hooks.zoom())
  }

  // ==================== 缩放 / 平移 ====================
  const zoomAt = (clientX: number, clientY: number, next: number) => {
    const z = clampZoom(next)
    if (z === hooks.zoom()) {
      return
    }
    const el = hooks.viewport()
    if (!el) {
      return
    }
    const rect = el.getBoundingClientRect()
    const anchor = { x: clientX - rect.left, y: clientY - rect.top }
    // 先算出锚点下的图片坐标，再用新 zoom 反推 pan —— 缩放中心在右下角也不会偏
    const imagePoint = screenToImage(anchor.x, anchor.y, hooks.pan(), hooks.zoom())
    hooks.setZoom(z)
    hooks.setPan(panForZoomAnchor(anchor, imagePoint, z))
  }

  const onWheel = (e: WheelEvent) => {
    if (e.ctrlKey || e.metaKey) {
      zoomAt(e.clientX, e.clientY, hooks.zoom() * (e.deltaY < 0 ? 1.1 : 1 / 1.1))
      return
    }
    // 不按 Ctrl 时滚轮平移：触控板两指滑动就是天然的平移手势
    hooks.setPan({ x: hooks.pan().x - e.deltaX, y: hooks.pan().y - e.deltaY })
  }

  /** 适应窗口：留 24px 边距，最大不超过 1 倍（放大到 1 倍以上没有信息量） */
  const fit = () => {
    const el = hooks.viewport()
    if (!el) {
      return
    }
    const pad = 24
    const { width, height } = hooks.imageSize()
    const z = clampZoom(
      Math.min((el.clientWidth - pad * 2) / width, (el.clientHeight - pad * 2) / height, 1)
    )
    hooks.setZoom(z)
    hooks.setPan({
      x: Math.round((el.clientWidth - width * z) / 2),
      y: Math.round((el.clientHeight - height * z) / 2)
    })
  }

  /** 工具栏 +/- 用：以画布可视区中心为锚点缩放 */
  const zoomBy = (factor: number) => {
    const el = hooks.viewport()
    if (!el) {
      return
    }
    const rect = el.getBoundingClientRect()
    zoomAt(rect.left + el.clientWidth / 2, rect.top + el.clientHeight / 2, hooks.zoom() * factor)
  }

  /**
   * 端点吸附：屏幕距离 SNAP_PX 以内的墙端点/房间角点优先
   *
   * 为什么按屏幕像素算容差而不是图像像素：画布可能缩到 30%，
   * 图像里 12px 在屏幕上只有 4px，根本点不准；放大到 300% 时又显得太黏。
   */
  const SNAP_PX = 12
  const snapPoint = (p: { x: number; y: number }) => {
    const tol = SNAP_PX / Math.max(0.1, hooks.zoom())
    let best: { x: number; y: number } | null = null
    let bestDist = tol
    for (const w of hooks.walls() || []) {
      const cands = [
        { x: num(w.x1), y: num(w.y1) },
        { x: num(w.x2), y: num(w.y2) }
      ]
      for (const c of cands) {
        const d = Math.hypot(p.x - c.x, p.y - c.y)
        if (d < bestDist) {
          bestDist = d
          best = c
        }
      }
    }
    return best || p
  }

  /**
   * 画墙落点：第一次点设锚点，之后每点一次「上一锚点 → 当前点」成一段，
   * 并把当前点变成新锚点（连续画折线，不用每次重新起笔）。
   */
  const addWallPoint = (p: { x: number; y: number }) => {
    const snapped = snapPoint(p)
    const anchor = wallAnchor.value
    if (!anchor) {
      wallAnchor.value = snapped
      wallCursor.value = snapped
      return
    }
    // 两点太近（双击会连发两次 click）不成段，避免造出零长度墙被后端拒
    if (Math.hypot(snapped.x - anchor.x, snapped.y - anchor.y) < 3) {
      return
    }
    hooks.wallSegment({ x1: anchor.x, y1: anchor.y, x2: snapped.x, y2: snapped.y })
    wallAnchor.value = snapped
    wallCursor.value = snapped
  }

  const endWall = () => {
    wallAnchor.value = null
    wallCursor.value = null
  }

  // ==================== 按下：平移 / 开画 ====================
  const onViewportDown = (e: MouseEvent) => {
    if (e.button !== 0) {
      return
    }
    const mode = hooks.mode()
    if (mode === 'draw-rect') {
      const p = toImage(e.clientX, e.clientY)
      rectDrag.value = { startX: p.x, startY: p.y }
      draftRect.value = { x: roundCoord(p.x), y: roundCoord(p.y), w: 0, h: 0 }
      attach()
      return
    }
    if (mode === 'draw-polygon') {
      addPolygonPoint(toImage(e.clientX, e.clientY))
      return
    }
    if (mode === 'draw-wall') {
      addWallPoint(toImage(e.clientX, e.clientY))
      return
    }
    if (mode === 'calibrate') {
      const p = toImage(e.clientX, e.clientY)
      calibDrag.value = { startX: roundCoord(p.x), startY: roundCoord(p.y) }
      calibLine.value = { x1: roundCoord(p.x), y1: roundCoord(p.y), x2: roundCoord(p.x), y2: roundCoord(p.y) }
      attach()
      return
    }
    if (mode === 'draw-dimension') {
      const p = toImage(e.clientX, e.clientY)
      const anchor = dimAnchor.value
      if (!anchor) {
        dimAnchor.value = { x: roundCoord(p.x), y: roundCoord(p.y) }
        dimCursor.value = { x: roundCoord(p.x), y: roundCoord(p.y) }
        return
      }
      const seg = { x1: anchor.x, y1: anchor.y, x2: roundCoord(p.x), y2: roundCoord(p.y) }
      dimAnchor.value = null
      dimCursor.value = null
      hooks.addDimension(seg)
      return
    }
    if (mode === 'place-ap') {
      const p = toImage(e.clientX, e.clientY)
      hooks.placeAp(roundCoord(p.x), roundCoord(p.y))
      return
    }
    hooks.clearSelect()
    panDrag.value = { sx: e.clientX, sy: e.clientY, px: hooks.pan().x, py: hooks.pan().y }
    attach()
  }

  const onViewportMove = (e: MouseEvent) => {
    if (hooks.mode() === 'draw-polygon') {
      cursor.value = toImage(e.clientX, e.clientY)
    }
    if (hooks.mode() === 'draw-wall' && wallAnchor.value) {
      wallCursor.value = snapPoint(toImage(e.clientX, e.clientY))
    }
    if (hooks.mode() === 'draw-dimension') {
      dimCursor.value = toImage(e.clientX, e.clientY)
    }
  }

  // ==================== 点位 / 房间拖动 ====================
  /**
   * 正在「画东西」的模式：此时按住点位的手势意图是继续绘制，不是拖点位
   *
   * 取值来自 useDesigner（default 'view'）、useDesignerEdit（draw-rect/draw-polygon）、
   * index.vue（draw-wall/calibrate），没有 add-point 这类模式。
   */
  const DRAW_MODES: Record<string, string> = {
    'draw-wall': '画墙',
    'draw-rect': '画房间',
    'draw-polygon': '画轮廓'
  }
  /** 最小拖动距离（屏幕像素）：3px 以内视为手抖，不移动也不写库 */
  const DRAG_MIN_PX = 3

  /**
   * 点位按下：绘制模式一律放行，其余模式进入拖动
   *
   * 绘制模式（画墙/画房间/画轮廓）必须**先 return、不 preventDefault、不 selectItem**：
   * selectItem 会把 mode 切回 'view'，等于当场打断刚进入的绘制模式 ——
   * 第一次 mousedown 被吞掉不产生墙点，整段画墙就此终止（本轮回归）。
   * 放事件冒泡给画布，落笔才能正常生效。
   *
   * calibrate 也不拦截：标定起点允许落在点位上。
   */
  const onItemDown = (e: MouseEvent, item: any) => {
    if (e.button !== 0) {
      return
    }
    const mode = hooks.mode()
    if (DRAW_MODES[mode]) {
      return
    }
    if (mode === 'calibrate') {
      return
    }
    e.preventDefault()
    e.stopPropagation()
    hooks.selectItem(item)
    itemDrag.value = {
      item,
      x: num(item.posX),
      y: num(item.posY),
      ox: num(item.posX),
      oy: num(item.posY),
      sx: e.clientX,
      sy: e.clientY,
      moved: false
    }
    attach()
  }

  const onRoomDown = (e: MouseEvent, room: any) => {
    if (hooks.mode() !== 'view') {
      return
    }
    e.preventDefault()
    e.stopPropagation()
    hooks.selectRoom(room)
    const p = toImage(e.clientX, e.clientY)
    roomDrag.value = { room, ix: p.x, iy: p.y, dx: 0, dy: 0 }
    attach()
  }

  // ==================== 绘制房间轮廓 ====================
  const addPolygonPoint = (p: { x: number; y: number }) => {
    const pts = draftPoints.value
    const last = pts[pts.length - 1]
    // 双击会额外产生两个点，位置几乎重合 —— 3px 以内视为重复，直接忽略
    if (last && Math.abs(last.x - p.x) < 3 && Math.abs(last.y - p.y) < 3) {
      return
    }
    pts.push({ x: roundCoord(p.x), y: roundCoord(p.y) })
  }

  const finishPolygon = () => {
    if (draftPoints.value.length >= 3) {
      hooks.shapeDone({ shapeType: 2, polygon: draftPoints.value.map((p) => ({ ...p })) })
    }
    draftPoints.value = []
    cursor.value = null
  }

  const onDblClick = () => {
    if (hooks.mode() === 'draw-polygon') {
      finishPolygon()
    }
    // 双击结束连续画墙；墙已经一段段落库了，这里只是把锚点清掉
    if (hooks.mode() === 'draw-wall') {
      endWall()
    }
  }

  const onKeyDown = (e: KeyboardEvent) => {
    if (e.key === 'Enter' && hooks.mode() === 'draw-polygon') {
      finishPolygon()
    } else if (e.key === 'Escape') {
      draftPoints.value = []
      draftRect.value = null
      cursor.value = null
      rectDrag.value = null
      dimAnchor.value = null
      dimCursor.value = null
      endWall()
      if (hooks.mode() !== 'view') {
        hooks.cancelDraw()
      }
    }
  }

  // ==================== 拖拽源 → 画布 ====================
  const onDragOver = (e: DragEvent) => {
    if (e.dataTransfer) {
      e.dataTransfer.dropEffect = 'copy'
    }
  }

  const onDrop = (e: DragEvent) => {
    const raw = e.dataTransfer?.getData('application/x-plan-point')
    if (!raw) {
      return
    }
    let payload: any
    try {
      payload = JSON.parse(raw)
    } catch (err) {
      return
    }
    const p = toImage(e.clientX, e.clientY)
    hooks.dropPoint(roundCoord(p.x), roundCoord(p.y), payload)
  }

  // ==================== window 级事件挂载 ====================
  const onWindowMove = (e: MouseEvent) => {
    if (panDrag.value) {
      hooks.setPan({
        x: panDrag.value.px + (e.clientX - panDrag.value.sx),
        y: panDrag.value.py + (e.clientY - panDrag.value.sy)
      })
      return
    }
    if (itemDrag.value) {
      const d = itemDrag.value
      // 阈值内不更新坐标：点位纹丝不动，越过 3px 才开始跟手
      if (!d.moved) {
        if (Math.hypot(e.clientX - d.sx, e.clientY - d.sy) < DRAG_MIN_PX) {
          return
        }
        d.moved = true
      }
      const p = toImage(e.clientX, e.clientY)
      d.x = roundCoord(p.x)
      d.y = roundCoord(p.y)
      return
    }
    if (roomDrag.value) {
      const p = toImage(e.clientX, e.clientY)
      roomDrag.value.dx = roundCoord(p.x - roomDrag.value.ix)
      roomDrag.value.dy = roundCoord(p.y - roomDrag.value.iy)
      return
    }
    if (calibDrag.value) {
      const p = toImage(e.clientX, e.clientY)
      calibLine.value = {
        x1: calibDrag.value.startX,
        y1: calibDrag.value.startY,
        x2: roundCoord(p.x),
        y2: roundCoord(p.y)
      }
      return
    }
    if (rectDrag.value) {
      draftRect.value = normalizeRect(
        { x: rectDrag.value.startX, y: rectDrag.value.startY },
        toImage(e.clientX, e.clientY)
      )
    }
  }

  const onWindowUp = () => {
    if (itemDrag.value) {
      const d = itemDrag.value
      // 只有真的移动过（且超过 3px 阈值）才发请求：点一下选中不该产生写库
      if (d.moved && (d.x !== d.ox || d.y !== d.oy)) {
        hooks.commitItem(d.item, d.x, d.y)
      }
      itemDrag.value = null
    } else if (roomDrag.value) {
      const d = roomDrag.value
      if (d.dx !== 0 || d.dy !== 0) {
        hooks.commitRoom(d.room, d.dx, d.dy)
      }
      roomDrag.value = null
    } else if (calibDrag.value) {
      const line = calibLine.value
      calibDrag.value = null
      calibLine.value = null
      if (line) {
        const len = Math.hypot(line.x2 - line.x1, line.y2 - line.y1)
        // 太短的线算出来的比例尺误差极大（10px 差 1px 就 10%），直接忽略
        if (len >= 10) {
          hooks.calibrateDone(len)
        }
      }
    } else if (rectDrag.value) {
      const r = draftRect.value
      rectDrag.value = null
      draftRect.value = null
      // 小于 8px 的框多半是误点，不要造出一个看不见的房间
      if (r && r.w >= 8 && r.h >= 8) {
        hooks.shapeDone({ shapeType: 1, ...r })
      }
    }
    detach()
  }

  let attached = false
  const attach = () => {
    if (attached) {
      return
    }
    attached = true
    window.addEventListener('mousemove', onWindowMove)
    window.addEventListener('mouseup', onWindowUp)
  }
  const detach = () => {
    if (!attached) {
      return
    }
    attached = false
    window.removeEventListener('mousemove', onWindowMove)
    window.removeEventListener('mouseup', onWindowUp)
  }

  onMounted(() => window.addEventListener('keydown', onKeyDown))
  onBeforeUnmount(() => {
    detach()
    window.removeEventListener('keydown', onKeyDown)
  })

  // 退出绘制模式要把草稿清掉，否则下次进来会看到上一次没画完的半截轮廓
  watch(hooks.mode, (mode) => {
    if (mode === 'view') {
      draftRect.value = null
      draftPoints.value = []
      cursor.value = null
      dimAnchor.value = null
      dimCursor.value = null
    }
    // 画墙的锚点也要清：留在别处再点一下，会从上一个锚点凭空拉出一段墙
    if (mode !== 'draw-wall') {
      endWall()
    }
  })

  const draftLine = computed(() => {
    const pts = draftPoints.value.map((p) => `${p.x},${p.y}`)
    if (cursor.value) {
      pts.push(`${roundCoord(cursor.value.x)},${roundCoord(cursor.value.y)}`)
    }
    return pts.join(' ')
  })

  return {
    panDrag,
    itemDrag,
    roomDrag,
    draftRect,
    draftPoints,
    cursor,
    draftLine,
    toImage,
    zoomAt,
    zoomBy,
    fit,
    onWheel,
    onViewportDown,
    onViewportMove,
    onItemDown,
    onRoomDown,
    onDblClick,
    onDragOver,
    onDrop,
    wallAnchor,
    wallCursor,
    endWall,
    calibLine,
    dimAnchor,
    dimCursor
  }
}
