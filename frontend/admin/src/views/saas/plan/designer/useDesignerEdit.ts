/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import {
  addDesignerPoint,
  deleteDesignerItem,
  type DesignerItem,
  type DesignerRoom
} from '@/api/saas/plan/designer'
import { polygonAreaPx, toSquareMeters } from './canvasMath'
import type { DesignerState } from './useDesigner'
import type { useDesignerHistory } from './useDesignerHistory'
import type { useDesignerSnapshot } from './useDesignerSnapshot'

/** 生成前端临时标识（新建对象未回填服务端 id 时用于快照 idMap 回填） */
const genClientId = (prefix: string) =>
  `${prefix}-${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`

/**
 * 设计器写操作（本地编辑 + 快照自动保存）
 *
 * 保存策略（本文件的核心约定）：
 *   1. 本地优先：点位 / 房间 / 墙 / 开口的几何与属性改动先改本地对象，进入历史栈，
 *      由快照模块 650ms 防抖统一提交整份几何；不再每次拖拽调细粒度接口。
 *   2. 结构性变更（新增产品明细）仍走服务端接口：价格在服务端算，成功后重新拉聚合数据。
 *   3. 删除点位仍走服务端删除接口（不可撤销），成功后重新 load，保持现有行为。
 */
export function useDesignerEdit(
  d: DesignerState,
  history: ReturnType<typeof useDesignerHistory>,
  snapshot: ReturnType<typeof useDesignerSnapshot>
) {
  const message = useMessage()
  /** 正在绘制中的房间名（画完才落库） */
  const pendingRoomName = ref('')
  /** 正在"放到本层"的已有房间 id：画完轮廓后更新它，而不是新建一个 */
  const attachRoomId = ref<any>(null)

  /** 命中测试：点位落在哪个房间里（矩形直接用范围，多边形用射线法） */
  const roomAt = (x: number, y: number): DesignerRoom | null => {
    for (const room of d.activeRooms.value) {
      if ((room.shapeType ?? 1) === 1) {
        const rx = Number(room.rectX) || 0
        const ry = Number(room.rectY) || 0
        if (
          x >= rx &&
          x <= rx + (Number(room.rectW) || 0) &&
          y >= ry &&
          y <= ry + (Number(room.rectH) || 0)
        ) {
          return room
        }
        continue
      }
      const pts = room.polygon || []
      let inside = false
      for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
        const xi = Number(pts[i].x)
        const yi = Number(pts[i].y)
        const xj = Number(pts[j].x)
        const yj = Number(pts[j].y)
        if (yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi) {
          inside = !inside
        }
      }
      if (inside) {
        return room
      }
    }
    return null
  }

  /** 找离 (x,y) 最近的「有轮廓」房间 */
  const nearestRoom = (x: number, y: number): DesignerRoom | null => {
    let best: DesignerRoom | null = null
    let bestDist = Number.POSITIVE_INFINITY
    for (const room of d.activeRooms.value) {
      const isRect = (room.shapeType ?? 1) === 1
      if (isRect) {
        if (!(Number(room.rectW) > 0) || !(Number(room.rectH) > 0)) {
          continue
        }
      } else if ((room.polygon || []).length < 3) {
        continue
      }
      let cx: number
      let cy: number
      if (isRect) {
        cx = (Number(room.rectX) || 0) + (Number(room.rectW) || 0) / 2
        cy = (Number(room.rectY) || 0) + (Number(room.rectH) || 0) / 2
      } else {
        const pts = room.polygon || []
        cx = pts.reduce((s2, p2) => s2 + Number(p2.x ?? 0), 0) / pts.length
        cy = pts.reduce((s2, p2) => s2 + Number(p2.y ?? 0), 0) / pts.length
      }
      const dist = Math.hypot(x - cx, y - cy)
      if (dist < bestDist) {
        bestDist = dist
        best = room
      }
    }
    return best
  }

  // ==================== 放置点位 ====================
  const dropPoint = async (e: { x: number; y: number; payload: any }) => {
    // 优先级：手动选中的房间 > 落点所在的房间 > 最近的房间
    const hit = d.selectedRoom.value || roomAt(e.x, e.y)
    const room = hit || nearestRoom(e.x, e.y)
    if (!room) {
      message.warning('这个楼层还没有画出轮廓的房间：请先点「新建房间」，在画布上画出范围后再拖产品')
      return
    }
    if (!hit) {
      message.info(`已放到最近的房间「${room.name || '未命名区域'}」，可再拖到准确位置`)
    }
    try {
      if (e.payload.kind === 'item') {
        // 已有明细：只补坐标，本地改 + 历史 + 快照自动保存
        const item = d.selectedItemValueById(e.payload.itemId)
        if (item) {
          history.push(d.data.value)
          item.posX = e.x
          item.posY = e.y
          snapshot.markDirty()
        }
        return
      }
      const pointType = e.payload.pointType ?? d.pointType.value
      const autoIcon =
        e.payload.iconKey ||
        d.matchIconByProductName(e.payload.productName || e.payload.name, pointType) ||
        undefined
      await addDesignerPoint({
        planId: d.planId.value,
        roomId: room.id,
        productId: e.payload.productId,
        quantity: 1,
        x: e.x,
        y: e.y,
        pointType,
        iconKey: autoIcon
      })
      await d.load()
      history.clear()
      snapshot.syncRevision()
      d.selection.type = 'room'
      d.selection.id = room.id
    } catch (err: any) {
      message.error(err?.message || '放置失败')
    }
  }

  // ==================== 拖动落库（本地编辑） ====================
  const moveItem = (e: { item: DesignerItem; x: number; y: number }) => {
    const item = e.item
    history.push(d.data.value)
    item.posX = e.x
    item.posY = e.y
    snapshot.markDirty()
  }

  const moveRoom = (e: { room: DesignerRoom; dx: number; dy: number }) => {
    const room = e.room
    history.push(d.data.value)
    if ((room.shapeType ?? 1) === 1) {
      room.rectX = Math.round((Number(room.rectX) || 0) + e.dx)
      room.rectY = Math.round((Number(room.rectY) || 0) + e.dy)
    } else {
      room.polygon = (room.polygon || []).map((p) => ({
        x: Math.round(Number(p.x) + e.dx),
        y: Math.round(Number(p.y) + e.dy)
      }))
    }
    snapshot.markDirty()
  }

  // ==================== 绘制轮廓 ====================

  /** 把 PlanEditor 建好的房间放到当前楼层 */
  const attachRoom = (room: DesignerRoom) => {
    attachRoomId.value = room.id
    pendingRoomName.value = room.name || '未命名区域'
    d.creating.value = false
    d.mode.value = 'draw-rect'
  }

  const roomDraw = (v: { shapeType: number; name: string }) => {
    pendingRoomName.value = v.name || '未命名区域'
    if (!d.selectedRoom.value) {
      d.creating.value = true
    }
    d.mode.value = v.shapeType === 1 ? 'draw-rect' : 'draw-polygon'
  }

  const shapeDone = (shape: any) => {
    d.mode.value = 'view'
    const px = shape.shapeType === 1 ? Math.abs(shape.w * shape.h) : polygonAreaPx(shape.polygon)
    const areaSqm = toSquareMeters(px, d.activeFloorplan.value?.scaleRatio)
    history.push(d.data.value)

    if (attachRoomId.value) {
      const roomId = attachRoomId.value
      const room = d.activeRooms.value.find((r) => String(r.id) === String(roomId))
      if (room) {
        room.floorplanId = d.activeFloorplanId.value
        room.name = pendingRoomName.value || '未命名区域'
        room.shapeType = shape.shapeType
        room.rectX = shape.x
        room.rectY = shape.y
        room.rectW = shape.w
        room.rectH = shape.h
        room.polygon = shape.polygon
        room.areaSqm = areaSqm
      }
      attachRoomId.value = null
      snapshot.markDirty()
      return
    }

    if (d.creating.value && !d.selectedRoom.value) {
      const room: any = {
        id: null,
        clientId: genClientId('c'),
        floorplanId: d.activeFloorplanId.value,
        name: pendingRoomName.value || '未命名区域',
        shapeType: shape.shapeType,
        rectX: shape.x,
        rectY: shape.y,
        rectW: shape.w,
        rectH: shape.h,
        polygon: shape.polygon,
        areaSqm
      }
      d.activeFloorplan.value?.rooms.push(room)
      d.creating.value = false
      snapshot.markDirty()
      return
    }

    const selected = d.selectedRoom.value
    if (selected) {
      selected.shapeType = shape.shapeType
      selected.rectX = shape.x
      selected.rectY = shape.y
      selected.rectW = shape.w
      selected.rectH = shape.h
      selected.polygon = shape.polygon
      selected.areaSqm = areaSqm
      snapshot.markDirty()
    }
  }

  const roomSave = (v: { name: string; areaSqm: number | null }) => {
    const room = d.selectedRoom.value
    if (!room) {
      return
    }
    history.push(d.data.value)
    room.name = v.name
    room.areaSqm = v.areaSqm
    snapshot.markDirty()
    message.success('房间已保存')
  }

  // ==================== 删除 ====================
  const removeRoom = async () => {
    const room = d.selectedRoom.value
    if (!room) {
      return
    }
    try {
      await message.delConfirm(`确定删除房间「${room.name}」吗？房间里的点位必须先移走或删除。`)
    } catch {
      return
    }
    history.push(d.data.value)
    const rooms = d.activeFloorplan.value?.rooms || []
    const idx = rooms.findIndex((r) => String(r.id) === String(room.id))
    if (idx >= 0) {
      rooms.splice(idx, 1)
    }
    if (room.id) {
      snapshot.pendingDeleted.roomIds.push(room.id)
    }
    d.clearSelect()
    snapshot.markDirty()
  }

  const removeItem = async () => {
    const item = d.selectedItem.value
    if (!item) {
      return
    }
    try {
      await message.delConfirm(
        `确定删除点位「${item.productName || '未命名产品'}」吗？这会同时从清单里移除该明细。`
      )
    } catch {
      return
    }
    try {
      await deleteDesignerItem(item.id)
      d.clearSelect()
      await d.load()
      history.clear()
      snapshot.syncRevision()
    } catch (err: any) {
      message.error(err?.message || '删除失败')
    }
  }

  const rotationChange = () => {
    const item = d.selectedItem.value
    if (!item || item.posX == null) {
      return
    }
    history.push(d.data.value)
    item.rotation = d.rotationDraft.value
    snapshot.markDirty()
  }

  // ==================== 标定比例尺 ====================
  const calibrateDone = async (pixelLen: number) => {
    const fp = d.activeFloorplan.value
    d.mode.value = 'view'
    if (!fp) {
      return
    }
    let meters = ''
    try {
      const res: any = await ElMessageBox.prompt(
        `你画的线在图上长 ${Math.round(pixelLen)} 像素。请输入它实际有多少米（例如一堵 3.6 米的墙就填 3.6）：`,
        '标定比例尺',
        {
          inputPattern: /^\d+(\.\d+)?$/,
          inputErrorMessage: '请输入数字（米）',
          confirmButtonText: '确定',
          cancelButtonText: '取消'
        }
      )
      meters = res?.value ?? ''
    } catch {
      return
    }
    const m = Number(meters)
    if (!m || m <= 0) {
      return
    }
    const ratio = Math.round((pixelLen / m) * 100) / 100
    history.push(d.data.value)
    fp.scaleRatio = ratio
    snapshot.markDirty()
    message.success(`比例尺已设为 ${ratio} 像素/米，之后新建房间会自动算出面积`)
  }

  // ==================== 墙 / 开口（本地编辑） ====================

  /** 落一段新墙：本地入列，快照保存时提交 */
  const wallSegment = (seg: { x1: number; y1: number; x2: number; y2: number }, material: string, thicknessPx: number) => {
    const fpId = d.activeFloorplanId.value
    if (!fpId || !d.data.value) {
      return
    }
    history.push(d.data.value)
    d.data.value.walls = d.data.value.walls || []
    d.data.value.walls.push({
      id: null,
      clientId: genClientId('w'),
      floorplanId: fpId,
      x1: seg.x1,
      y1: seg.y1,
      x2: seg.x2,
      y2: seg.y2,
      wallType: 1,
      material,
      thicknessPx,
      opacity: 1,
      heightM: 1.3,
      openings: []
    })
    snapshot.markDirty()
  }

  /** 改选中墙的材质 / 厚度 / 类型 / 颜色 / 不透明度 / 高度 */
  const updateWall = (wall: any, patch: any) => {
    if (!wall) {
      return
    }
    history.push(d.data.value)
    if (patch.material !== undefined) wall.material = patch.material
    if (patch.thicknessPx !== undefined) wall.thicknessPx = patch.thicknessPx
    if (patch.wallType !== undefined) wall.wallType = patch.wallType
    if (patch.color !== undefined) wall.color = patch.color
    if (patch.opacity !== undefined) wall.opacity = patch.opacity
    if (patch.heightM !== undefined) wall.heightM = patch.heightM
    if (patch.realThicknessM !== undefined) wall.realThicknessM = patch.realThicknessM
    snapshot.markDirty()
  }

  const removeSelectedWall = async (wall: any) => {
    if (!wall) {
      return
    }
    try {
      await message.delConfirm('删除这段墙？墙上的门窗开口会一起删除，但点位不受影响。')
    } catch {
      return
    }
    history.push(d.data.value)
    const walls = d.data.value?.walls || []
    const idx = walls.findIndex((w) => String(w.id) === String(wall.id) && w.clientId === wall.clientId)
    if (idx >= 0) {
      const removed = walls.splice(idx, 1)[0]
      if (removed?.id) {
        snapshot.pendingDeleted.wallIds.push(removed.id)
      }
      for (const o of removed?.openings || []) {
        if (o.id) {
          snapshot.pendingDeleted.openingIds.push(o.id)
        }
      }
    }
    d.clearSelect()
    snapshot.markDirty()
  }

  /** 在选中墙的中点加一个门 / 窗 / 洞 */
  const addOpening = (wall: any, openingType: 1 | 2 | 3) => {
    if (!wall) {
      return
    }
    history.push(d.data.value)
    wall.openings = wall.openings || []
    wall.openings.push({
      id: null,
      clientId: genClientId('o'),
      wallId: wall.id ?? undefined,
      wallClientId: wall.clientId,
      openingType,
      offsetRatio: 0.5,
      widthPx: Math.min(80, Math.max(28, Math.round(Math.hypot(Number(wall.x2) - Number(wall.x1), Number(wall.y2) - Number(wall.y1)) / 4))),
      material: null,
      deviceId: null,
      manualState: 0,
      heightM: null
    })
    snapshot.markDirty()
  }

  /** 手开门 / 手关门：按 manualState 翻转（0 开 / 1 关） */
  const toggleOpening = (wall: any, op: any) => {
    if (!wall) {
      return
    }
    history.push(d.data.value)
    op.manualState = op.manualState === 0 ? 1 : 0
    snapshot.markDirty()
  }

  const removeOpening = (wall: any, op: any) => {
    if (!wall) {
      return
    }
    history.push(d.data.value)
    const openings = wall.openings || []
    const idx = openings.findIndex((o) => String(o.id) === String(op.id) && o.clientId === op.clientId)
    if (idx >= 0) {
      const removed = openings.splice(idx, 1)[0]
      if (removed?.id) {
        snapshot.pendingDeleted.openingIds.push(removed.id)
      }
    }
    snapshot.markDirty()
  }

  return {
    dropPoint,
    moveItem,
    moveRoom,
    attachRoom,
    roomDraw,
    shapeDone,
    roomSave,
    removeRoom,
    removeItem,
    rotationChange,
    calibrateDone,
    wallSegment,
    updateWall,
    removeSelectedWall,
    addOpening,
    toggleOpening,
    removeOpening
  }
}
