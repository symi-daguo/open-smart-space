/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 方案数据 → 程序化 3D 场景（meter 坐标系）
 *
 * 职责：
 *  - 墙体：按门窗洞口切分，合并为单 mesh（1~2 次 draw call）；同时产出 2D 碰撞线段供漫游使用；
 *  - 楼地面：ShapeGeometry + 程序化木地板 / 瓷砖贴图，房间着色与房间标签 sprite；
 *  - 家具：furniture_json 简化体块，按材质档合并（顶点色）；
 *  - 设备：每个点位一个 MarkerRig（见 rig.ts）；
 *  - 路径：manifest.paths 的 Tube 流动线；
 *  - exportMode=true 时输出纯色材质 + 命名节点的 GLB 友好场景（无贴图 / 无特效）。
 */
import { THREE, mergeGeometries } from './three'
import type { BoundsInfo, BuildPlanSceneInput, CollisionSeg, MarkerRig, PlanSceneData, RoomInfo, TwinPathRig } from './internal'
import {
  createPlanFrame,
  roomIdOf,
  roomPolygonPx,
  polygonCentroid,
  polygonArea,
  type PlanPoint
} from './manifest'
import { collectFurnitureGeometries, type FurnitureBuckets } from './furniture'
import { createMarkerRig } from './rig'
import {
  classifyRoomKind,
  computeRoomBoxes,
  detectPlanStyle,
  floorKindOf,
  generateHomeFurniture,
  generateOfficeExtras,
  generateOfficePlacements,
  type PlanStyle
} from './autoLayout'
import { buildCeilingSystems } from './ceiling'
import { collectOfficeKitGeometries, type OfficeKit } from './officeKit'

const clamp = (v: number, lo: number, hi: number) => Math.max(lo, Math.min(hi, v))

interface OpeningInterval {
  start: number
  end: number
  type: number
  sill: number
  top: number
}

interface WallPiece {
  a: number
  b: number
  y0: number
  y1: number
}

const normalizeOpenings = (raw: any, len: number, frame: any, wallH: number): OpeningInterval[] => {
  if (!Array.isArray(raw) || !raw.length) return []
  const items: OpeningInterval[] = []
  for (const op of raw) {
    if (!op) continue
    const type = Number(op.openingType) || 1
    const wPx = Number(op.widthPx)
    const w = clamp((Number.isFinite(wPx) && wPx > 0 ? wPx : 800) / frame.ppm, 0.5, Math.max(0.5, len * 0.82))
    const ratio = clamp(Number.isFinite(Number(op.offsetRatio)) ? Number(op.offsetRatio) : 0.5, 0, 1)
    let start = clamp(ratio * len - w / 2, 0, Math.max(0, len - w))
    const end = Math.min(len, start + w)
    const hM = Number(op.heightM)
    let sill = 0
    let top: number
    if (type === 2) {
      sill = 0.9
      const winH = clamp(Number.isFinite(hM) && hM > 0 ? hM : 1.4, 0.4, wallH - sill - 0.1)
      top = Math.min(wallH - 0.08, sill + winH)
    } else {
      const openH = clamp(Number.isFinite(hM) && hM > 0 ? hM : type === 3 ? 2.2 : 2.1, 1.7, wallH - 0.08)
      top = openH
    }
    if (end - start < 0.2 || top <= sill + 0.1) continue
    if (start < 0) start = 0
    items.push({ start, end, type, sill, top })
  }
  items.sort((a, b) => a.start - b.start)
  // 合并重叠洞口（保留第一个）
  const out: OpeningInterval[] = []
  let cursor = 0
  for (const it of items) {
    if (it.start < cursor - 0.01) continue
    out.push(it)
    cursor = it.end
  }
  return out
}

const wallPiecesFor = (ops: OpeningInterval[], len: number, wallH: number): WallPiece[] => {
  const pieces: WallPiece[] = []
  let cursor = 0
  for (const op of ops) {
    if (op.start - cursor > 0.02) pieces.push({ a: cursor, b: op.start, y0: 0, y1: wallH })
    if (op.sill > 0.05) pieces.push({ a: op.start, b: op.end, y0: 0, y1: op.sill })
    if (op.top < wallH - 0.02) pieces.push({ a: op.start, b: op.end, y0: op.top, y1: wallH })
    cursor = op.end
  }
  if (len - cursor > 0.02) pieces.push({ a: cursor, b: len, y0: 0, y1: wallH })
  return pieces
}

const makeExportMaterials = () => {
  const mk = (opt: any) => new THREE.MeshStandardMaterial(opt)
  return {
    wall: mk({ color: 0xf4f1ea, roughness: 0.92 }),
    slab: mk({ color: 0xefede7, roughness: 0.95 }),
    wood: mk({ color: 0xd3ba95, roughness: 0.72 }),
    tile: mk({ color: 0xe2dfd8, roughness: 0.45 }),
    door: mk({ color: 0xb68d61, roughness: 0.62 }),
    frame: mk({ color: 0x5e6672, roughness: 0.55 }),
    glass: mk({ color: 0xbfe3ff, roughness: 0.05, transparent: true, opacity: 0.3 }),
    device: mk({ color: 0xf7f8fb, roughness: 0.45 }),
    deviceDark: mk({ color: 0x39404d, roughness: 0.5 }),
    furnSoft: mk({ vertexColors: true, roughness: 0.92 }),
    furnSemi: mk({ vertexColors: true, roughness: 0.66 }),
    furnHard: mk({ vertexColors: true, roughness: 0.34 }),
    furnGlass: mk({ vertexColors: true, roughness: 0.08, transparent: true, opacity: 0.3 }),
    furnMetal: mk({ vertexColors: true, roughness: 0.3, metalness: 0.65 }),
    dispose() {
      for (const k of ['wall','slab','wood','tile','door','frame','glass','device','deviceDark','furnSoft','furnSemi','furnHard','furnGlass','furnMetal']) {
        ;(this as any)[k]?.dispose?.()
      }
    }
  }
}

/** 房间名关键词 → 瓷砖地面（厨卫阳台） */
const isWetRoom = (name: string) => /厨|卫|浴|阳台|洗衣|厕所|kitchen|bath|balcony|toilet|wc/i.test(name)

export const buildPlanScene = (input: BuildPlanSceneInput): PlanSceneData => {
  const { manifest, floorplan, rooms: srcRooms, walls: srcWalls, items, systems, lib, exportMode = false } = input
  const frame = createPlanFrame(floorplan)
  const wallH = clamp(Number(input.wallHeight) || Number((floorplan as any)?.ceilingHeight) || 2.8, 2.2, 4.6)
  const cutH = 1.22
  const em = exportMode ? makeExportMaterials() : null
  const M: any = exportMode ? em : lib
  const mergeFn = mergeGeometries!
  const extraDispose: Array<() => void> = []
  if (em) extraDispose.push(() => em.dispose())
  const style: PlanStyle =
    input.style === 'office' || input.style === 'home'
      ? input.style
      : detectPlanStyle({
          planName: manifest.name || (floorplan as any)?.name,
          rooms: srcRooms,
          items
        })
  const roomBoxes = computeRoomBoxes(srcRooms || [], frame, frame.ppm)

  const root = new THREE.Group()
  root.name = `Twin_${manifest.id}`
  const wallsGroup = new THREE.Group()
  wallsGroup.name = 'Walls'
  const furnitureGroup = new THREE.Group()
  furnitureGroup.name = 'Furniture'
  const labelsGroup = new THREE.Group()
  labelsGroup.name = 'RoomLabels'
  const pathsGroup = new THREE.Group()
  pathsGroup.name = 'Paths'
  root.add(wallsGroup, furnitureGroup, labelsGroup, pathsGroup)

  // 房间轮廓与场景范围
  const roomPolys = new Map<string, PlanPoint[]>()
  const roomCenters = new Map<string, PlanPoint>()
  let minX = Infinity
  let maxX = -Infinity
  let minZ = Infinity
  let maxZ = -Infinity
  const include = (x: number, z: number) => {
    if (x < minX) minX = x
    if (x > maxX) maxX = x
    if (z < minZ) minZ = z
    if (z > maxZ) maxZ = z
  }
  for (const r of srcRooms || []) {
    const pts = roomPolygonPx(r)
    if (pts.length < 3) continue
    roomPolys.set(roomIdOf(r), pts)
    roomCenters.set(roomIdOf(r), polygonCentroid(pts))
    for (const p of pts) include(frame.toX(p.x), frame.toZ(p.y))
  }
  for (const w of srcWalls || []) {
    for (const [x, y] of [
      [w.x1, w.y1],
      [w.x2, w.y2]
    ]) {
      const nx = Number(x)
      const ny = Number(y)
      if (Number.isFinite(nx) && Number.isFinite(ny)) include(frame.toX(nx), frame.toZ(ny))
    }
  }
  for (const it of items || []) {
    const px = Number(it.posX)
    const py = Number(it.posY)
    if (Number.isFinite(px) && Number.isFinite(py)) include(frame.toX(px), frame.toZ(py))
  }
  if (!Number.isFinite(minX)) {
    minX = -4
    maxX = 4
    minZ = -3
    maxZ = 3
  }
  const pad = 0.6
  minX -= pad
  maxX += pad
  minZ -= pad
  maxZ += pad
  const width = Math.max(2, maxX - minX)
  const depth = Math.max(2, maxZ - minZ)
  const centerX = (minX + maxX) / 2
  const centerZ = (minZ + maxZ) / 2
  const bounds: BoundsInfo = { minX, maxX, minZ, maxZ, width, depth, height: wallH }

  // ===== 楼地面 + 房间着色 + 标签 =====
  const woodGeos: any[] = []
  const tileGeos: any[] = []
  const carpetGeos: any[] = []
  const roomsInfo: RoomInfo[] = []
  const roomNodeByName = new Map<string, string>()
  for (const n of manifest.nodes) {
    if (n.kind === 'room') roomNodeByName.set(n.id, n.mesh_node)
  }
  const labelTextures: any[] = []
  extraDispose.push(() => {
    for (const t of labelTextures) t.dispose?.()
  })

  ;(manifest.rooms || []).forEach((room, idx) => {
    const pts = roomPolys.get(room.id)
    if (!pts || pts.length < 3) return
    const shape = new THREE.Shape(pts.map((p) => new THREE.Vector2(frame.toX(p.x), -frame.toZ(p.y))))
    const geo = new THREE.ShapeGeometry(shape)
    geo.rotateX(-Math.PI / 2)
    const c = roomCenters.get(room.id) || polygonCentroid(pts)
    const cx = frame.toX(c.x)
    const cz = frame.toZ(c.y)
    const area = room.area_m2 || Math.round((polygonArea(pts) / (frame.ppm * frame.ppm)) * 10) / 10
    let rMinX = Infinity
    let rMaxX = -Infinity
    let rMinZ = Infinity
    let rMaxZ = -Infinity
    for (const p of pts) {
      const x = frame.toX(p.x)
      const z = frame.toZ(p.y)
      rMinX = Math.min(rMinX, x)
      rMaxX = Math.max(rMaxX, x)
      rMinZ = Math.min(rMinZ, z)
      rMaxZ = Math.max(rMaxZ, z)
    }
    const span = Math.max(rMaxX - rMinX, rMaxZ - rMinZ, 2.2)
    const wet = isWetRoom(room.name)
    const floorKind = floorKindOf(classifyRoomKind(room.name), room.name, style)

    if (exportMode) {
      const mesh = new THREE.Mesh(geo, wet ? em!.tile : em!.wood)
      mesh.name = roomNodeByName.get(room.id) || `Room_${idx}`
      mesh.receiveShadow = true
      root.add(mesh)
    } else {
      ;(floorKind === 'carpet' ? carpetGeos : floorKind === 'tile' ? tileGeos : woodGeos).push(geo)
    }

    // 房间着色层（半透明，可被过滤/选中时高亮）
    let tint: any = null
    if (!exportMode && manifest.ui?.room_tint !== false) {
      const tintGeo = new THREE.ShapeGeometry(shape)
      tintGeo.rotateX(-Math.PI / 2)
      const baseOpacity = style === 'office' ? 0.075 : 0.22
      const tintMat = new THREE.MeshBasicMaterial({
        color: style === 'office' ? '#8fa9c6' : room.color || '#6fa8ff',
        transparent: true,
        opacity: baseOpacity,
        depthWrite: false,
        side: THREE.DoubleSide
      })
      tint = new THREE.Mesh(tintGeo, tintMat)
      tint.position.y = 0.012 + idx * 0.0007
      tint.renderOrder = 1
      tint.userData.roomId = room.id
      tint.userData.baseOpacity = baseOpacity
      root.add(tint)
      extraDispose.push(() => {
        tintGeo.dispose?.()
        tintMat.dispose?.()
      })
    }

    // 房间标签（CanvasTexture Sprite，永远面向相机且压在墙体之上）
    let label: any = null
    if (!exportMode && manifest.ui?.show_room_labels !== false) {
      label = makeRoomLabel(room.name, area)
      label.position.set(cx, 1.7, cz)
      labelsGroup.add(label)
      if ((label.material as any)?.map) labelTextures.push((label.material as any).map)
    }

    let nodeGroup: any = null
    if (!exportMode) {
      nodeGroup = new THREE.Group()
      nodeGroup.name = roomNodeByName.get(room.id) || `Room_${idx}`
      nodeGroup.position.set(cx, 0, cz)
      nodeGroup.userData.roomId = room.id
      root.add(nodeGroup)
    }

    roomsInfo.push({
      roomId: room.id,
      nodeId: room.id,
      name: room.name,
      areaSqm: area,
      color: room.color || '#6fa8ff',
      centerX: cx,
      centerZ: cz,
      span,
      tint,
      label,
      nodeGroup
    })
  })

  const mergeToMesh = (geos: any[], material: any, name: string, cast: boolean, receive: boolean) => {
    if (!geos.length) return null
    let merged: any
    if (geos.length === 1) {
      merged = geos[0]
    } else {
      merged = mergeFn(geos)
      for (const g of geos) g.dispose?.()
    }
    const mesh = new THREE.Mesh(merged, material)
    mesh.name = name
    mesh.castShadow = cast
    mesh.receiveShadow = receive
    return mesh
  }

  const woodMesh = exportMode ? null : mergeToMesh(woodGeos, lib.floorWood, 'Floors_Wood', false, true)
  const tileMesh = exportMode ? null : mergeToMesh(tileGeos, lib.floorTile, 'Floors_Tile', false, true)
  const carpetMesh = exportMode ? null : mergeToMesh(carpetGeos, lib.floorCarpet, 'Floors_Carpet', false, true)
  if (woodMesh) root.add(woodMesh)
  if (tileMesh) root.add(tileMesh)
  if (carpetMesh) root.add(carpetMesh)

  // ===== 墙体 =====
  const wallGeos: any[] = []
  const doorGeos: any[] = []
  const frameGeos: any[] = []
  const glassGeos: any[] = []
  const wallCapGeos: any[] = []
  const skirtingGeos: any[] = []
  const collision: CollisionSeg[] = []

  for (const w of srcWalls || []) {
    const x1p = Number(w.x1)
    const y1p = Number(w.y1)
    const x2p = Number(w.x2)
    const y2p = Number(w.y2)
    if (![x1p, y1p, x2p, y2p].every(Number.isFinite)) continue
    const x1 = frame.toX(x1p)
    const z1 = frame.toZ(y1p)
    const x2 = frame.toX(x2p)
    const z2 = frame.toZ(y2p)
    const dx = x2 - x1
    const dz = z2 - z1
    const len = Math.hypot(dx, dz)
    if (len < 0.1) continue
    const dirX = dx / len
    const dirZ = dz / len
    const thickness = clamp(
      Number((w as any).realThicknessM) > 0
        ? Number((w as any).realThicknessM)
        : Number((w as any).thicknessPx) > 0
          ? Number((w as any).thicknessPx) / frame.ppm
          : 0.12,
      0.06,
      0.45
    )
    const angle = Math.atan2(dz, dx)
    const rotY = -angle
    // 视觉墙厚：按真实墙厚等比收窄（剖切俯视时不显笨重），碰撞仍以视觉厚度为准
    const visThick = exportMode ? thickness : clamp(thickness > 0.19 ? thickness * 0.68 : thickness * 0.72, 0.07, 0.17)
    const wallMatrix = (dist: number, y: number, extraRot = 0) =>
      new THREE.Matrix4()
        .makeTranslation(x1 + dirX * dist, y, z1 + dirZ * dist)
        .multiply(new THREE.Matrix4().makeRotationY(rotY + extraRot))

    const ops = normalizeOpenings((w as any).openings, len, frame, wallH)
    const pieces = wallPiecesFor(ops, len, wallH)
    for (const p of pieces) {
      const segLen = p.b - p.a
      if (segLen <= 0.015) continue
      const geo = new THREE.BoxGeometry(segLen, p.y1 - p.y0, visThick)
      const m = wallMatrix((p.a + p.b) / 2, (p.y0 + p.y1) / 2)
      geo.applyMatrix4(m)
      wallGeos.push(geo)
      if (!exportMode) {
        // 墙顶压条（仅整高墙段）
        if (p.y0 <= 0.001 && p.y1 >= wallH - 0.02) {
          const cap = new THREE.BoxGeometry(segLen + 0.008, 0.028, visThick + 0.02)
          cap.applyMatrix4(wallMatrix((p.a + p.b) / 2, wallH + 0.014))
          wallCapGeos.push(cap)
        }
        // 踢脚线（落地墙段）
        if (p.y0 <= 0.001) {
          const sk = new THREE.BoxGeometry(segLen, 0.1, visThick + 0.022)
          sk.applyMatrix4(wallMatrix((p.a + p.b) / 2, 0.05))
          skirtingGeos.push(sk)
        }
      }
      if (p.y0 < 0.95 && p.y1 - p.y0 > 0.35) {
        collision.push({
          x1: x1 + dirX * p.a,
          z1: z1 + dirZ * p.a,
          x2: x1 + dirX * p.b,
          z2: z1 + dirZ * p.b,
          half: visThick / 2
        })
      }
    }

    for (const op of ops) {
      const mid = (op.start + op.end) / 2
      const ow = op.end - op.start
      if (op.type === 1) {
        // 门框
        const frameT = 0.07
        const jambL = new THREE.BoxGeometry(frameT, op.top, visThick + 0.04)
        jambL.applyMatrix4(wallMatrix(op.start - frameT / 2, op.top / 2))
        frameGeos.push(jambL)
        const jambR = new THREE.BoxGeometry(frameT, op.top, visThick + 0.04)
        jambR.applyMatrix4(wallMatrix(op.end + frameT / 2, op.top / 2))
        frameGeos.push(jambR)
        const lintel = new THREE.BoxGeometry(ow + frameT * 2, frameT, visThick + 0.04)
        lintel.applyMatrix4(wallMatrix(mid, op.top + frameT / 2))
        frameGeos.push(lintel)
        // 门扇：半开 28°，让视线能看进房间
        const leafW = Math.max(0.3, ow - 0.06)
        const leafH = Math.max(1.4, op.top - 0.05)
        const leaf = new THREE.BoxGeometry(leafW, leafH, 0.045)
        const leafM = new THREE.Matrix4()
          .makeTranslation(x1 + dirX * op.start, 0, z1 + dirZ * op.start)
          .multiply(new THREE.Matrix4().makeRotationY(rotY + 0.5))
          .multiply(new THREE.Matrix4().makeTranslation(leafW / 2, leafH / 2 + 0.02, 0))
        leaf.applyMatrix4(leafM)
        doorGeos.push(leaf)
        if (!exportMode) {
          // 门把手（两侧）
          for (const side of [-1, 1]) {
            const handle = new THREE.BoxGeometry(0.12, 0.026, 0.03)
            handle.applyMatrix4(
              leafM
                .clone()
                .multiply(new THREE.Matrix4().makeTranslation(leafW / 2 - 0.14, -0.06, side * 0.038))
            )
            frameGeos.push(handle)
          }
        }
      } else if (op.type === 2) {
        const winH = op.top - op.sill
        const ft = 0.055
        const glass = new THREE.BoxGeometry(ow - 0.08, winH - 0.08, 0.02)
        glass.applyMatrix4(wallMatrix(mid, op.sill + winH / 2))
        glassGeos.push(glass)
        const topB = new THREE.BoxGeometry(ow, ft, visThick + 0.03)
        topB.applyMatrix4(wallMatrix(mid, op.top - ft / 2))
        frameGeos.push(topB)
        const botB = new THREE.BoxGeometry(ow, ft, visThick + 0.03)
        botB.applyMatrix4(wallMatrix(mid, op.sill + ft / 2))
        frameGeos.push(botB)
        const leftB = new THREE.BoxGeometry(ft, winH, visThick + 0.03)
        leftB.applyMatrix4(wallMatrix(op.start + ft / 2, op.sill + winH / 2))
        frameGeos.push(leftB)
        const rightB = new THREE.BoxGeometry(ft, winH, visThick + 0.03)
        rightB.applyMatrix4(wallMatrix(op.end - ft / 2, op.sill + winH / 2))
        frameGeos.push(rightB)
        if (!exportMode) {
          // 宽窗中梃 + 窗台板
          if (ow > 1.2) {
            const mull = new THREE.BoxGeometry(0.045, winH - 0.08, visThick + 0.02)
            mull.applyMatrix4(wallMatrix(mid, op.sill + winH / 2))
            frameGeos.push(mull)
            if (ow > 2.2) {
              const mullL = new THREE.BoxGeometry(0.035, winH - 0.08, visThick + 0.02)
              mullL.applyMatrix4(wallMatrix(op.start + ow * 0.25, op.sill + winH / 2))
              frameGeos.push(mullL)
              const mullR = new THREE.BoxGeometry(0.035, winH - 0.08, visThick + 0.02)
              mullR.applyMatrix4(wallMatrix(op.start + ow * 0.75, op.sill + winH / 2))
              frameGeos.push(mullR)
            }
          }
          const sill = new THREE.BoxGeometry(ow + 0.08, 0.035, visThick + 0.1)
          sill.applyMatrix4(wallMatrix(mid, op.sill + 0.012))
          wallCapGeos.push(sill)
        }
      }
    }
  }

  const addWallMesh = (mesh: any, parent: any = wallsGroup) => {
    if (mesh) {
      parent.add(mesh)
    }
  }
  addWallMesh(
    mergeToMesh(wallGeos, M.wall, 'Walls_Main', true, true)
  )
  addWallMesh(mergeToMesh(doorGeos, M.door || lib.doorWood, 'Doors', true, true))
  addWallMesh(mergeToMesh(frameGeos, M.frame || lib.frameDark, 'Frames', true, true))
  const glassMesh = mergeToMesh(glassGeos, M.glass || lib.glass, 'WindowGlass', false, true)
  addWallMesh(glassMesh)
  if (!exportMode) {
    addWallMesh(mergeToMesh(wallCapGeos, lib.wallCap, 'WallCaps', false, true))
    addWallMesh(mergeToMesh(skirtingGeos, lib.skirting, 'Skirting', false, true))
  }

  // ===== 家具 =====
  const buckets: FurnitureBuckets = { soft: [], semi: [], hard: [], glass: [], metal: [] }
  const manualCount = collectFurnitureGeometries((floorplan as any)?.furnitureJson, frame, buckets, collision)
  if (!manualCount && roomBoxes.length) {
    // 无家具 JSON：家居风程序化自动布置；办公风补充湿区/茶水间洁具与台面；
    // 办公套件缺失（加载失败/离线/导出模式）时叠加程序化基础家具兜底，保证房间不空置
    let autoList: any[]
    if (style === 'office') {
      autoList = generateOfficeExtras(roomBoxes, frame.ppm)
      if (!input.officeKit || exportMode) autoList = autoList.concat(generateHomeFurniture(roomBoxes, frame.ppm))
    } else {
      autoList = generateHomeFurniture(roomBoxes, frame.ppm)
    }
    if (autoList.length) collectFurnitureGeometries(autoList, frame, buckets, collision)
  }
  // 办公风：CC0 办公家具套件（已加载时按共享材质合并，每材质 1 个 draw call）
  if (style === 'office' && !exportMode && input.officeKit && roomBoxes.length) {
    const kit = input.officeKit as OfficeKit
    const placements = generateOfficePlacements(roomBoxes)
    const out: Record<string, any[]> = {}
    try {
      collectOfficeKitGeometries(kit, placements, out, collision)
    } catch {
      /* 套件摆放失败时不影响程序化场景 */
    }
    for (const key of Object.keys(out)) {
      const mat = lib.office?.[key]
      const geos = out[key]
      if (!mat || !geos?.length) continue
      const glassy = key === 'glass'
      const mesh = mergeToMesh(geos, mat, `OfficeKit_${key}`, !glassy, true)
      if (mesh) {
        mesh.frustumCulled = false
        furnitureGroup.add(mesh)
      }
    }
  }
  const furnPairs: Array<[keyof FurnitureBuckets, any]> = [
    ['soft', M.furnSoft || lib.furnSoft],
    ['semi', M.furnSemi || lib.furnSemi],
    ['hard', M.furnHard || lib.furnHard],
    ['glass', M.furnGlass || lib.furnGlass],
    ['metal', M.furnMetal || lib.furnMetal]
  ]
  for (const [key, mat] of furnPairs) {
    const mesh = mergeToMesh(buckets[key], mat, `Furniture_${key}`, key !== 'glass', true)
    if (mesh) furnitureGroup.add(mesh)
  }

  // ===== 办公风顶部机电（中央空调风管 / 水管 / 桥架 / 灯带 / 机房机柜） =====
  let ceilingGroup: any = null
  let ceilingFlow: PlanSceneData['ceilingFlow'] = null
  let ceilingLightMat: any = null
  if (style === 'office' && !exportMode && roomBoxes.length) {
    try {
      let pxMinX = Infinity
      let pxMaxX = -Infinity
      let pxMinY = Infinity
      let pxMaxY = -Infinity
      for (const b of roomBoxes) {
        pxMinX = Math.min(pxMinX, b.minPxX)
        pxMaxX = Math.max(pxMaxX, b.maxPxX)
        pxMinY = Math.min(pxMinY, b.minPxY)
        pxMaxY = Math.max(pxMaxY, b.maxPxY)
      }
      const hvacActive = (items || []).some((it: any) => {
        const v = it?.deviceVisual
        if (!v) return false
        const dom = String(v.domain || '').toLowerCase()
        return (dom === 'climate' || dom === 'fan') && v.on !== false
      })
      const ceil = buildCeilingSystems({
        boxes: roomBoxes,
        pxBounds: { minX: pxMinX, maxX: pxMaxX, minY: pxMinY, maxY: pxMaxY },
        frame,
        wallHeight: wallH,
        lib,
        hvacActive
      })
      ceilingGroup = ceil.group
      root.add(ceilingGroup)
      ceilingFlow = ceil.flowMat ? { mat: ceil.flowMat, map: ceil.flowMap, speed: 0.55 } : null
      ceilingLightMat = ceil.lightMat
    } catch {
      ceilingGroup = null
    }
  }

  // ===== 底座 + 接影地面 =====
  const slabGeo = new THREE.BoxGeometry(width + 0.4, 0.08, depth + 0.4)
  const slab = new THREE.Mesh(slabGeo, M.slab || lib.slab)
  slab.position.set(centerX, -0.045, centerZ)
  slab.receiveShadow = true
  slab.name = 'BaseSlab'
  root.add(slab)
  extraDispose.push(() => slabGeo.dispose?.())

  if (!exportMode) {
    const shadowGeo = new THREE.PlaneGeometry(width + 6, depth + 6)
    const shadow = new THREE.Mesh(shadowGeo, new THREE.ShadowMaterial({ opacity: 0.14 }))
    shadow.rotation.x = -Math.PI / 2
    shadow.position.set(centerX, -0.09, centerZ)
    shadow.receiveShadow = true
    shadow.name = 'GroundShadow'
    root.add(shadow)
    extraDispose.push(() => {
      shadowGeo.dispose?.()
      shadow.material.dispose?.()
    })
  }

  // ===== 设备标记 =====
  const markers = new Map<string, MarkerRig>()
  const pickables: any[] = []
  const bindingsByNode = new Map<string, any>()
  for (const b of manifest.bindings || []) bindingsByNode.set(b.node_id, b)
  const itemById = new Map<string, any>()
  for (const it of items || []) itemById.set(String(it.id), it)

  for (const node of manifest.nodes) {
    if (node.kind === 'room') continue
    const binding = bindingsByNode.get(node.id)
    const adapter = binding?.adapter || 'switch'
    const itemId = binding?.options?.item_id != null ? String(binding.options.item_id) : null
    const item = itemId ? itemById.get(itemId) : null
    const px = Number(item?.posX)
    const py = Number(item?.posY)
    if (!Number.isFinite(px) || !Number.isFinite(py)) continue
    const modelPref = (itemId && input.deviceModels?.[itemId]) || input.deviceModels?.[adapter] || ''
    const rig = createMarkerRig({
      node,
      adapter,
      system: systems[node.id] || 'control_panel',
      itemId,
      x: frame.toX(px),
      z: frame.toZ(py),
      pickRadius: node.pick_radius,
      lib,
      extraDispose,
      exportMode,
      model: modelPref
    })
    root.add(rig.group)
    if (!exportMode) {
      markers.set(node.id, rig)
      pickables.push(rig.pick)
    }
  }

  // ===== 路径（manifest.paths） =====
  const paths: TwinPathRig[] = []
  for (const p of manifest.paths || []) {
    if (!Array.isArray(p.points) || p.points.length < 2) continue
    if (p.visible === false) continue
    const curve = new THREE.CatmullRomCurve3(p.points.map((pt) => new THREE.Vector3(pt[0], pt[1], pt[2])))
    const tubeGeo = new THREE.TubeGeometry(curve, Math.max(24, p.points.length * 14), 0.035, 8, false)
    const mat = new THREE.MeshBasicMaterial({
      color: p.color || '#4dd7ff',
      transparent: true,
      opacity: 0.75,
      depthWrite: false,
      blending: THREE.AdditiveBlending
    })
    const mesh = new THREE.Mesh(tubeGeo, mat)
    mesh.name = `Path_${p.id}`
    pathsGroup.add(mesh)
    paths.push({ id: p.id, mesh, mat, style: p.style || 'static', sourceEntity: p.source_entity || null })
    extraDispose.push(() => {
      tubeGeo.dispose?.()
      mat.dispose?.()
    })
  }

  return {
    root,
    wallsGroup,
    furnitureGroup,
    labelsGroup,
    pathsGroup,
    markers,
    pickables,
    rooms: roomsInfo,
    collision,
    bounds,
    wallHeight: wallH,
    cutHeight: cutH,
    paths,
    extraDispose,
    ceilingGroup,
    ceilingFlow,
    ceilingLightMat,
    style
  }
}

/** 房间标签 Sprite（白色圆角卡片 + 房间名 + 面积） */
export const makeRoomLabel = (name: string, areaSqm: number): any => {
  const pad = 24
  const titleSize = 30
  const subSize = 22
  const title = `${name}`
  const sub = `${areaSqm > 0 ? areaSqm.toFixed(1) : '—'} ㎡`
  const canvas = document.createElement('canvas')
  const ctx = canvas.getContext('2d')!
  const measureFont = `600 ${titleSize}px system-ui, -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif`
  ctx.font = measureFont
  const textW = ctx.measureText(title).width
  ctx.font = `500 ${subSize}px system-ui, -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif`
  const subW = ctx.measureText(sub).width
  const w = Math.ceil(Math.max(textW, subW) + pad * 2)
  const h = 116
  canvas.width = w
  canvas.height = h
  const c = canvas.getContext('2d')!
  c.clearRect(0, 0, w, h)
  // 圆角卡片
  const r = 26
  c.beginPath()
  c.moveTo(r, 4)
  c.arcTo(w - 4, 4, w - 4, h - 4, r)
  c.arcTo(w - 4, h - 4, 4, h - 4, r)
  c.arcTo(4, h - 4, 4, 4, r)
  c.arcTo(4, 4, w - 4, 4, r)
  c.closePath()
  c.fillStyle = 'rgba(255,255,255,0.9)'
  c.fill()
  c.lineWidth = 2
  c.strokeStyle = 'rgba(47,124,246,0.22)'
  c.stroke()
  c.textAlign = 'center'
  c.textBaseline = 'middle'
  c.fillStyle = '#1f2a3d'
  c.font = measureFont
  c.fillText(title, w / 2, 42)
  c.fillStyle = '#64748b'
  c.font = `500 ${subSize}px system-ui, -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif`
  c.fillText(sub, w / 2, 78)

  const tex = new THREE.CanvasTexture(canvas)
  tex.colorSpace = THREE.SRGBColorSpace
  tex.anisotropy = 4
  tex.needsUpdate = true
  const mat = new THREE.SpriteMaterial({
    map: tex,
    transparent: true,
    depthTest: false,
    depthWrite: false
  })
  const sprite = new THREE.Sprite(mat)
  const worldH = 0.42
  sprite.scale.set((worldH * w) / h, worldH, 1)
  sprite.renderOrder = 18
  sprite.userData.roomName = name
  return sprite
}