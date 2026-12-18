import { ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import {
  addDesignerPoint,
  batchSavePositions,
  deleteDesignerItem,
  deleteRoom,
  saveFloorplan,
  saveItemPosition,
  saveRoomShape,
  type DesignerItem,
  type DesignerRoom
} from '@/api/saas/plan/designer'
import { polygonAreaPx, toSquareMeters } from './canvasMath'
import type { DesignerState } from './useDesigner'

/**
 * 设计器的写操作（点位落库、房间轮廓、删除、批量保存）
 *
 * 保存策略（本文件的核心约定）：
 *   1. 拖完就存 —— 点位/房间拖拽结束立刻调单点接口，不攒着等整页保存。
 *      设计器最不能接受的失败是"拖了 40 个点位，一次整页保存挂掉全丢"。
 *   2. 乐观更新 —— 先改本地对象让界面跟手，失败时按快照回滚并提示。
 *   3. 结构性变更（新增/删除）一律重新拉聚合数据：这类操作频率低，
 *      本地回填容易和"后端算出来的金额"对不上（比如价格规则在服务端）。
 */
export function useDesignerEdit(d: DesignerState) {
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

  /**
   * 找离 (x,y) 最近的「有轮廓」房间
   *
   * 为什么需要：点位必须挂房间才能落库，但用户拖产品时经常没先点房间
   * （页面上只有一行小字提示「先选中房间再拖」），拖下去只弹一句警告就没了，
   * 看起来像"拖拽没反应"。这里兜底到最近的房间：至少让点位落下，
   * 用户之后再拖到准确位置。
   *
   * 只算有轮廓的房间 —— 没轮廓的房间（方案刚创建时那个空壳）没有可用坐标，
   * 算出来的距离没有意义。
   */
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

  /** 房间 → 保存用的 VO（形状字段原样带上，后端按 shape_type 取用） */
  const roomPayload = (room: DesignerRoom) => ({
    id: room.id,
    planId: d.planId.value,
    floorplanId: room.floorplanId ?? d.activeFloorplanId.value,
    name: room.name,
    shapeType: room.shapeType ?? 1,
    rectX: room.rectX,
    rectY: room.rectY,
    rectW: room.rectW,
    rectH: room.rectH,
    polygon: room.polygon || undefined,
    areaSqm: room.areaSqm ?? null
  })

  // ==================== 放置点位 ====================
  const dropPoint = async (e: { x: number; y: number; payload: any }) => {
    // 优先级：手动选中的房间 > 落点所在的房间 > 最近的房间
    // 最后这层兜底是必须的 —— 用户拖产品时一般不会先点房间，只弹「请先选中房间」
    // 等于拖拽完全无效（实测：产品库有数据、拖了也没反应）。
    const hit = d.selectedRoom.value || roomAt(e.x, e.y)
    const room = hit || nearestRoom(e.x, e.y)
    if (!room) {
      // 一个带轮廓的房间都没有，这时拖拽确实无从落点，提示要说清缺什么、怎么补
      message.warning('这个楼层还没有画出轮廓的房间：请先点「新建房间」，在画布上画出范围后再拖产品')
      return
    }
    if (!hit) {
      // 兜底命中：告诉用户落到了哪儿，否则点位出现在离鼠标很远的地方会以为错了
      message.info(`已放到最近的房间「${room.name || '未命名房间'}」，可再拖到准确位置`)
    }
    try {
      if (e.payload.kind === 'item') {
        // 已有明细：只补坐标，房间不变
        await saveItemPosition({ itemId: e.payload.itemId, x: e.x, y: e.y })
      } else {
        const pointType = e.payload.pointType ?? d.pointType.value
        // 图标优先级：面板上手动选的 > 按产品名自动匹配 > 后端按类型兜底
        // 「按产品名匹配」这条是用户明确要的：拖「吸顶灯」下去就该是吸顶灯图标，
        // 而不是每个产品都变成同一个通用灯泡。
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
          // 图标库选中的标识必须一起落库：不传的话后端只能按 point_type 兜底，
          // 面板上辛苦选的「吸顶灯」到了方案里会变成通用灯泡图标
          iconKey: autoIcon
        })
      }
      await d.load()
      d.selection.type = 'room'
      d.selection.id = room.id
    } catch (err: any) {
      message.error(err?.message || '放置失败')
    }
  }

  // ==================== 拖动落库（乐观更新） ====================
  const moveItem = async (e: { item: DesignerItem; x: number; y: number }) => {
    const item = e.item
    const before = { x: item.posX, y: item.posY }
    // 乐观更新：先改本地，界面立刻跟手；失败再回滚
    item.posX = e.x
    item.posY = e.y
    d.dirty.value = true
    try {
      await saveItemPosition({ itemId: item.id, x: e.x, y: e.y, rotation: Number(item.rotation) || 0 })
      d.dirty.value = false
    } catch (err: any) {
      item.posX = before.x
      item.posY = before.y
      d.dirty.value = true
      message.error(err?.message || '点位位置保存失败，已回滚到原位')
    }
  }

  const moveRoom = async (e: { room: DesignerRoom; dx: number; dy: number }) => {
    const room = e.room
    const before = {
      x: room.rectX,
      y: room.rectY,
      polygon: (room.polygon || []).map((p) => ({ ...p }))
    }
    if ((room.shapeType ?? 1) === 1) {
      room.rectX = Math.round((Number(room.rectX) || 0) + e.dx)
      room.rectY = Math.round((Number(room.rectY) || 0) + e.dy)
    } else {
      room.polygon = (room.polygon || []).map((p) => ({
        x: Math.round(Number(p.x) + e.dx),
        y: Math.round(Number(p.y) + e.dy)
      }))
    }
    d.dirty.value = true
    try {
      await saveRoomShape(roomPayload(room))
      d.dirty.value = false
    } catch (err: any) {
      room.rectX = before.x
      room.rectY = before.y
      room.polygon = before.polygon
      d.dirty.value = true
      message.error(err?.message || '房间位置保存失败，已回滚')
    }
  }

  // ==================== 绘制轮廓 ====================
  /**
   * 把 PlanEditor 建好的房间放到当前楼层
   *
   * 这些房间没有 floorplan_id，画布上根本看不见；点一下即进入绘制模式，
   * 画完轮廓的同时把 floorplan_id 一起写进去（saveRoomShape 支持带 id 的更新）。
   */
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

  const shapeDone = async (shape: any) => {
    d.mode.value = 'view'
    const px = shape.shapeType === 1 ? Math.abs(shape.w * shape.h) : polygonAreaPx(shape.polygon)
    const areaSqm = toSquareMeters(px, d.activeFloorplan.value?.scaleRatio)
    try {
      if (attachRoomId.value) {
        const roomId = attachRoomId.value
        await saveRoomShape({
          id: roomId,
          planId: d.planId.value,
          floorplanId: d.activeFloorplanId.value,
          name: pendingRoomName.value || '未命名区域',
          shapeType: shape.shapeType,
          rectX: shape.x,
          rectY: shape.y,
          rectW: shape.w,
          rectH: shape.h,
          polygon: shape.polygon,
          areaSqm
        })
        attachRoomId.value = null
        await d.load()
        d.selection.type = 'room'
        d.selection.id = roomId
      } else if (d.creating.value && !d.selectedRoom.value) {
        const id = await saveRoomShape({
          planId: d.planId.value,
          floorplanId: d.activeFloorplanId.value,
          name: pendingRoomName.value || '未命名区域',
          shapeType: shape.shapeType,
          rectX: shape.x,
          rectY: shape.y,
          rectW: shape.w,
          rectH: shape.h,
          polygon: shape.polygon,
          areaSqm
        })
        d.creating.value = false
        await d.load()
        d.selection.type = 'room'
        d.selection.id = id
      } else if (d.selectedRoom.value) {
        await saveRoomShape({
          ...roomPayload(d.selectedRoom.value),
          shapeType: shape.shapeType,
          rectX: shape.x,
          rectY: shape.y,
          rectW: shape.w,
          rectH: shape.h,
          polygon: shape.polygon,
          areaSqm
        })
        await d.load()
      }
      d.dirty.value = false
    } catch (err: any) {
      message.error(err?.message || '轮廓保存失败')
    }
  }

  const roomSave = async (v: { name: string; areaSqm: number | null }) => {
    const room = d.selectedRoom.value
    if (!room) {
      return
    }
    room.name = v.name
    room.areaSqm = v.areaSqm
    try {
      await saveRoomShape({ ...roomPayload(room), name: v.name, areaSqm: v.areaSqm })
      d.dirty.value = false
      message.success('房间已保存')
    } catch (err: any) {
      message.error(err?.message || '房间保存失败')
    }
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
    try {
      await deleteRoom(room.id)
      d.clearSelect()
      await d.load()
    } catch (err: any) {
      message.error(err?.message || '删除失败')
    }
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
    } catch (err: any) {
      message.error(err?.message || '删除失败')
    }
  }

  const rotationChange = async () => {
    const item = d.selectedItem.value
    if (!item || item.posX == null) {
      return
    }
    item.rotation = d.rotationDraft.value
    try {
      await saveItemPosition({
        itemId: item.id,
        x: Number(item.posX),
        y: Number(item.posY),
        rotation: d.rotationDraft.value
      })
    } catch (err: any) {
      message.error(err?.message || '旋转角度保存失败')
    }
  }

  // ==================== 标定比例尺 ====================
  /**
   * 在画布上拉一条线 → 问实际米数 → 算 scaleRatio 存库
   *
   * 为什么要有这个：原来只能在「楼层设置」里填一个数字，用户根本不知道该填多少，
   * 于是面积永远是空的（toSquareMeters 要求 scaleRatio > 0），只能手填面积。
   * 改成"画一条你知道长度的线（比如一堵 3.6 米的墙）"，比值自然就出来了。
   */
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
    try {
      // 必须带 imageUrl：PlanFloorplanSaveReqVO 上有 @NotBlank
      await saveFloorplan({
        id: fp.id,
        planId: d.planId.value,
        name: fp.name || '一层平面图',
        imageUrl: fp.imageUrl,
        imageWidth: fp.imageWidth,
        imageHeight: fp.imageHeight,
        scaleRatio: ratio,
        floorIndex: fp.floorIndex,
        sort: fp.sort
      })
      await d.load()
      message.success(`比例尺已设为 ${ratio} 像素/米，之后新建房间会自动算出面积`)
    } catch (err: any) {
      message.error(err?.message || '保存比例尺失败')
    }
  }

  // ==================== 整页保存 ====================
  const saveAll = async () => {
    const payload = (d.data.value?.floorplans || []).flatMap((f) =>
      f.items
        .filter((it) => it.posX != null && it.posY != null)
        .map((it) => ({
          itemId: it.id,
          x: Number(it.posX),
          y: Number(it.posY),
          rotation: Number(it.rotation) || 0
        }))
    )
    if (!payload.length) {
      d.dirty.value = false
      message.success('没有需要保存的点位')
      return
    }
    d.saving.value = true
    try {
      await batchSavePositions(payload)
      d.dirty.value = false
      message.success(`已保存 ${payload.length} 个点位`)
    } catch (err: any) {
      d.dirty.value = true
      message.error(err?.message || '批量保存失败')
    } finally {
      d.saving.value = false
    }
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
    saveAll,
    calibrateDone
  }
}
