/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 办公风顶部机电（MEP）与机房设备
 *
 * 纯程序化几何，按材质合并为少量 draw call：
 *  - 中央空调主风管 + 房间支管 + 保温层接缝 + 吊架
 *  - 冷冻水 / 热水管（蓝 / 橙）、消防喷淋管（红）、电缆桥架
 *  - 线性灯带、嵌入式空调风口、气流方向示意面（由 scene.ts 驱动滚动）
 *  - 服务器机房：机柜、精密空调、运行指示灯
 *
 * 全部挂在独立的 CeilingMEP 组，不参与「剖切」缩放，因此始终悬浮在天花高度可见。
 */
import { THREE, mergeGeometries } from './three'
import type { RoomBox } from './autoLayout'

export interface CeilingInput {
  boxes: RoomBox[]
  /** 平面像素范围（用于走廊/主干管走向） */
  pxBounds: { minX: number; maxX: number; minY: number; maxY: number }
  frame: any
  wallHeight: number
  lib: any
  /** 是否已有开启的空调（决定初始气流强度） */
  hvacActive?: boolean
}

export interface CeilingResult {
  group: any
  flowMat: any
  flowMap: any
  lightMat: any
  active: boolean
}

export const buildCeilingSystems = (input: CeilingInput): CeilingResult => {
  const { boxes, frame, wallHeight: wallH, lib } = input
  const group = new THREE.Group()
  group.name = 'CeilingMEP'
  const buckets = new Map<any, any[]>()
  const flowGeos: any[] = []

  const pushGeo = (mat: any, geo: any, matrix?: any) => {
    if (matrix) geo.applyMatrix4(matrix)
    const arr = buckets.get(mat) || []
    arr.push(geo)
    buckets.set(mat, arr)
  }
  const M4 = (x: number, y: number, z: number, rotY = 0) =>
    new THREE.Matrix4().makeTranslation(x, y, z).multiply(new THREE.Matrix4().makeRotationY(rotY))

  /** 世界坐标（米）长方体 */
  const box = (
    mat: any,
    w: number,
    h: number,
    d: number,
    x: number,
    y: number,
    z: number,
    rotY = 0
  ) => {
    pushGeo(mat, new THREE.BoxGeometry(w, h, d), M4(x, y, z, rotY))
  }
  /** 两点之间的圆管（XZ 平面） */
  const addPipe = (mat: any, r: number, x1: number, z1: number, x2: number, z2: number, y: number, seg = 8) => {
    const dx = x2 - x1
    const dz = z2 - z1
    const len = Math.hypot(dx, dz)
    if (len < 0.05) return
    const geo = new THREE.CylinderGeometry(r, r, len, seg, 1, false)
    geo.rotateZ(Math.PI / 2)
    const angle = Math.atan2(-dz, dx)
    pushGeo(mat, geo, M4((x1 + x2) / 2, y, (z1 + z2) / 2, angle))
  }

  // ============ 走廊主干走向 ============
  const corridors = boxes.filter((b) => b.kind === 'corridor')
  let trunkZ = 0
  let trunkX0 = Infinity
  let trunkX1 = -Infinity
  if (corridors.length) {
    let zsum = 0
    for (const c of corridors) {
      zsum += c.cz
      trunkX0 = Math.min(trunkX0, c.cx - c.w / 2 + 0.6)
      trunkX1 = Math.max(trunkX1, c.cx + c.w / 2 - 0.6)
    }
    trunkZ = zsum / corridors.length
  } else if (boxes.length) {
    for (const b of boxes) {
      trunkX0 = Math.min(trunkX0, b.cx - b.w / 2 + 0.8)
      trunkX1 = Math.max(trunkX1, b.cx + b.w / 2 - 0.8)
      trunkZ += b.cz
    }
    trunkZ /= boxes.length
  }
  if (!Number.isFinite(trunkX0) || trunkX1 - trunkX0 < 1) {
    trunkX0 = frame.toX(input.pxBounds.minX) + 0.8
    trunkX1 = frame.toX(input.pxBounds.maxX) - 0.8
    trunkZ = frame.toZ((input.pxBounds.minY + input.pxBounds.maxY) / 2)
  }
  const trunkLen = trunkX1 - trunkX0
  const trunkMidX = (trunkX0 + trunkX1) / 2

  // 主风管（保温银色）+ 每 1.6m 一道法兰接缝
  box(lib.ductInsulated, trunkLen, 0.3, 0.52, trunkMidX, wallH - 0.36, trunkZ)
  box(lib.duct, trunkLen + 0.08, 0.05, 0.6, trunkMidX, wallH - 0.18, trunkZ) // 顶部吊装槽
  const joints = Math.max(2, Math.floor(trunkLen / 1.6))
  for (let i = 0; i <= joints; i++) {
    const x = trunkX0 + (trunkLen * i) / joints
    box(lib.duct, 0.07, 0.36, 0.58, x, wallH - 0.36, trunkZ)
  }
  // 吊架
  for (let i = 0; i <= joints; i += 2) {
    const x = trunkX0 + (trunkLen * i) / joints
    box(lib.cableTray, 0.05, wallH - 0.38, 0.05, x, (wallH - 0.38 + wallH) / 2 - 0.02, trunkZ - 0.3)
    box(lib.cableTray, 0.05, wallH - 0.38, 0.05, x, (wallH - 0.38 + wallH) / 2 - 0.02, trunkZ + 0.3)
  }
  // 主干水管：冷冻水（蓝）、热水（橙）、消防喷淋（红）
  addPipe(lib.pipeBlue, 0.055, trunkX0, trunkZ + 0.42, trunkX1, trunkZ + 0.42, wallH - 0.12)
  addPipe(lib.pipeOrange, 0.05, trunkX0, trunkZ - 0.42, trunkX1, trunkZ - 0.42, wallH - 0.16)
  addPipe(lib.pipeRed, 0.042, trunkX0, trunkZ + 0.72, trunkX1, trunkZ + 0.72, wallH - 0.1)
  // 电缆桥架（主干另一侧）
  box(lib.cableTray, trunkLen, 0.07, 0.42, trunkMidX, wallH - 0.09, trunkZ - 0.78)
  for (let i = 0; i <= joints; i += 2) {
    const x = trunkX0 + (trunkLen * i) / joints
    box(lib.ventDark, 0.05, 0.16, 0.06, x, wallH - 0.18, trunkZ - 0.78)
  }
  // 主干阀门装饰（蓝色/橙色各几个）
  for (let i = 1; i < 4; i++) {
    const x = trunkX0 + (trunkLen * i) / 4
    box(lib.duct, 0.1, 0.14, 0.14, x, wallH - 0.12, trunkZ + 0.42)
    box(lib.duct, 0.1, 0.14, 0.14, x, wallH - 0.16, trunkZ - 0.42)
  }

  // ============ 各房间支管、风口、灯带 ============
  for (const b of boxes) {
    if (b.kind === 'corridor') {
      // 走廊：线性灯管 + 烟感/喷淋点缀
      const n = Math.max(1, Math.round(b.w / 4.5))
      for (let i = 0; i < n; i++) {
        const x = b.cx - b.w / 2 + ((i + 0.5) * b.w) / n
        box(lib.lightPanel, Math.min(2.4, b.w / n - 0.6), 0.04, 0.16, x, wallH - 0.06, b.cz)
        box(lib.duct, 0.06, 0.05, 0.22, x, wallH - 0.03, b.cz)
      }
      continue
    }
    if (b.kind === 'server') {
      // 机房：桥架环线 + 独立送风
      box(lib.cableTray, b.w - 0.8, 0.06, 0.32, b.cx, wallH - 0.1, b.cz - 1.3)
      box(lib.cableTray, b.w - 0.8, 0.06, 0.32, b.cx, wallH - 0.1, b.cz + 1.3)
      box(lib.ductInsulated, 0.42, 0.26, b.d - 1.4, b.cx, wallH - 0.4, b.cz)
    }
    // 支管：从主干垂直分支到房间中心
    const dz = b.cz - trunkZ
    const dx = b.cx - trunkX0
    const absDz = Math.abs(dz)
    if (absDz > 0.6) {
      box(lib.ductInsulated, 0.34, 0.24, absDz, b.cx, wallH - 0.38, (trunkZ + b.cz) / 2)
      box(lib.duct, 0.42, 0.3, 0.07, b.cx, wallH - 0.38, b.cz - Math.sign(dz) * 0.6)
      // 支管冷水/热水管
      addPipe(lib.pipeBlue, 0.03, b.cx + 0.24, Math.sign(dz) * 0.8 + trunkZ, b.cx + 0.24, b.cz, wallH - 0.12)
      addPipe(lib.pipeOrange, 0.028, b.cx - 0.24, Math.sign(dz) * 0.8 + trunkZ, b.cx - 0.24, b.cz, wallH - 0.16)
    } else if (dx >= 0 && dx <= trunkLen) {
      // 房间直接落在主干上：短立管连接
      box(lib.ductInsulated, 0.34, 0.24, 1.0, b.cx, wallH - 0.38, trunkZ)
    }

    // 嵌入式四面出风空调面板 + 气流示意
    const diffuser = b.area >= 10 || b.kind === 'open_office' || b.kind === 'meeting' || b.kind === 'manager'
    if (diffuser) {
      box(lib.ceilingPad, 0.9, 0.055, 0.9, b.cx, wallH - 0.17, b.cz)
      box(lib.ventDark, 0.7, 0.025, 0.7, b.cx, wallH - 0.205, b.cz)
      for (let s = -1; s <= 1; s++) {
        box(lib.ceilingPad, 0.62, 0.02, 0.04, b.cx, wallH - 0.198, b.cz + s * 0.18)
        box(lib.ceilingPad, 0.04, 0.02, 0.62, b.cx + s * 0.18, wallH - 0.198, b.cz)
      }
      const flow = new THREE.PlaneGeometry(1.7, 1.7)
      flow.rotateX(-Math.PI / 2)
      flow.translate(b.cx, wallH - 0.13, b.cz)
      flowGeos.push(flow)
    }
    // 线性灯带：按面积均匀布 1~4 条
    const lampCount = Math.max(1, Math.min(4, Math.floor(b.area / 24) + (b.kind === 'open_office' ? 1 : 0)))
    const longW = b.w >= b.d
    for (let i = 0; i < lampCount; i++) {
      const t = lampCount === 1 ? 0 : (i / (lampCount - 1) - 0.5) * (longW ? b.d : b.w) * 0.62
      const len = Math.min(1.5, (longW ? b.w : b.d) * 0.36)
      if (longW) {
        box(lib.lightPanel, len, 0.035, 0.13, b.cx, wallH - 0.07, b.cz + t)
        box(lib.duct, len + 0.06, 0.02, 0.17, b.cx, wallH - 0.045, b.cz + t)
      } else {
        box(lib.lightPanel, 0.13, 0.035, len, b.cx + t, wallH - 0.07, b.cz)
        box(lib.duct, 0.17, 0.02, len + 0.06, b.cx + t, wallH - 0.045, b.cz)
      }
    }
  }

  // ============ 服务器机房：机柜 + 精密空调 ============
  const addRack = (x: number, z: number, rot: number, idx: number) => {
    const cos = Math.cos(rot)
    const sin = Math.sin(rot)
    const lx = (u: number, v: number) => x + u * cos + v * sin
    const lz = (u: number, v: number) => z - u * sin + v * cos
    box(lib.serverBody, 0.64, 2.05, 1.0, x, 1.03, z, rot)
    box(lib.serverPanel, 0.54, 1.86, 0.035, lx(0, 0.51), 1.04, lz(0, 0.51), rot)
    for (let r = 0; r < 6; r++) {
      const y = 1.72 - r * 0.27
      box(lib.serverBody, 0.48, 0.17, 0.02, lx(0, 0.535), y, lz(0, 0.535), rot)
      box(lib.ledGreen, 0.025, 0.025, 0.015, lx(-0.17, 0.55), y + 0.035, lz(-0.17, 0.55), rot)
      box(lib.ledBlue, 0.025, 0.025, 0.015, lx(-0.1, 0.55), y + 0.035, lz(-0.1, 0.55), rot)
      if ((idx + r) % 3 === 0) {
        box(lib.ledGreen, 0.025, 0.025, 0.015, lx(0.14, 0.55), y - 0.02, lz(0.14, 0.55), rot)
      }
    }
  }
  const serverRooms = boxes.filter((b) => b.kind === 'server')
  for (const s of serverRooms) {
    const rackCount = Math.max(2, Math.min(4, Math.floor((s.d - 2.2) / 1.15)))
    const startZ = s.cz - ((rackCount - 1) * 1.12) / 2
    for (let i = 0; i < rackCount; i++) {
      const z = startZ + i * 1.12
      addRack(s.cx - s.w / 2 + 0.52, z, Math.PI / 2, i)
      addRack(s.cx + s.w / 2 - 0.52, z, -Math.PI / 2, i + 3)
    }
    const acX = s.cx
    const acZ = s.cz - s.d / 2 + 0.5
    box(lib.wallCap, 1.0, 1.95, 0.62, acX, 0.98, acZ)
    box(lib.ventDark, 0.78, 0.55, 0.03, acX, 1.42, acZ + 0.32)
    for (let i = 0; i < 5; i++) {
      box(lib.ceilingPad, 0.7, 0.035, 0.02, acX, 1.22 + i * 0.1, acZ + 0.34)
    }
    box(lib.ledBlue, 0.06, 0.03, 0.02, acX - 0.24, 1.84, acZ + 0.32)
    box(lib.ceilingPad, 0.3, 0.09, 0.02, acX + 0.12, 1.84, acZ + 0.32)
  }

  // ============ 合并输出 ============
  const mergeFn = mergeGeometries!
  for (const [mat, geos] of buckets) {
    if (!geos.length) continue
    let merged: any
    if (geos.length === 1) merged = geos[0]
    else {
      merged = mergeFn(geos)
      for (const g of geos) g.dispose?.()
    }
    if (!merged) continue
    const mesh = new THREE.Mesh(merged, mat)
    mesh.name = `MEP_${mat === lib.duct ? 'Duct' : mat === lib.lightPanel ? 'Lights' : 'Part'}`
    mesh.frustumCulled = false
    group.add(mesh)
  }
  let flowMat: any = null
  let flowMap: any = null
  if (flowGeos.length) {
    let merged: any
    if (flowGeos.length === 1) merged = flowGeos[0]
    else {
      merged = mergeFn(flowGeos)
      for (const g of flowGeos) g.dispose?.()
    }
    if (merged) {
      flowMat = lib.ceilingFlow
      flowMap = lib.flowMap
      const flowMesh = new THREE.Mesh(merged, flowMat)
      flowMesh.name = 'MEP_Airflow'
      flowMesh.renderOrder = 4
      flowMesh.frustumCulled = false
      group.add(flowMesh)
    }
  }
  return {
    group,
    flowMat,
    flowMap,
    lightMat: lib.lightPanel,
    active: !!input.hvacActive
  }
}