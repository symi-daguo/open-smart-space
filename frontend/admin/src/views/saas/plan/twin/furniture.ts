/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 方案家具 JSON → 简化几何体（按材质档合并，参考项目既有 3D 的低 draw call 策略）
 *
 * 所有形体都由基础几何体拼装（完全自绘），不依赖任何第三方 3D 资产；
 * 颜色来自 furniture_json 的 color 或内置中性色板。
 */
import { THREE } from './three'
import type { PlanFrame } from './manifest'
import type { CollisionSeg } from './internal'

export type PartBucket = 'soft' | 'semi' | 'hard' | 'glass' | 'metal'
export type FurnitureBuckets = Record<PartBucket, any[]>

interface PlanFurniture {
  type?: string
  key?: string
  name?: string
  w?: number
  d?: number
  h?: number
  color?: string
  x?: number
  y?: number
  rot?: number
}

const PALETTE: Record<string, number> = {
  fabric: 0x9db3cf,
  fabricLight: 0xe9edf3,
  fabricBlue: 0x8aa4c8,
  wood: 0xc9a67c,
  woodDark: 0xa9855d,
  ceramic: 0xf3f5f8,
  screen: 0x232a36,
  green: 0x6caf7e,
  greenDark: 0x4f8f62,
  appliance: 0xe9edf3,
  metal: 0xb6bfcb,
  water: 0xa8d4ee,
  rug: 0xc6d0de
}

const SIZE: Record<string, [number, number, number]> = {
  bed: [1800, 2000, 520],
  sofa: [2000, 900, 850],
  chair: [460, 500, 900],
  table: [1200, 750, 750],
  cabinet: [1200, 550, 1320],
  rug: [2000, 1600, 20],
  tv: [1200, 140, 800],
  toilet: [700, 700, 760],
  sink: [900, 500, 850],
  bathtub: [1600, 750, 560],
  shower: [900, 900, 1320],
  plant: [600, 600, 1200],
  washer: [600, 600, 850],
  appliance: [650, 650, 1320],
  lamp: [360, 360, 1600],
  fridge: [700, 680, 1850],
  stove: [620, 500, 860],
  box: [800, 600, 800]
}

const parseColor = (raw: any, fallback: number): any => {
  if (typeof raw === 'string' && /^#?[0-9a-fA-F]{6}$/.test(raw)) {
    return new THREE.Color(raw.startsWith('#') ? raw : `#${raw}`)
  }
  return new THREE.Color(fallback)
}

const familyOf = (f: PlanFurniture): string => {
  const s = `${f.type || ''} ${f.key || ''} ${f.name || ''}`.toLowerCase()
  if (/rug|carpet|地毯|地垫/.test(s)) return 'rug'
  if (/bathtub|浴缸/.test(s)) return 'bathtub'
  if (/shower|淋浴/.test(s)) return 'shower'
  if (/toilet|\bwc\b|马桶|坐便/.test(s)) return 'toilet'
  if (/sink|basin|vanity|洗手台|台盆|浴室柜|水槽/.test(s)) return 'sink'
  if (/plant|绿植|盆栽|花艺/.test(s)) return 'plant'
  if (/lamp|落地灯|台灯/.test(s)) return 'lamp'
  if (/fridge|refrigerator|冰箱/.test(s)) return 'fridge'
  if (/stove|灶台|炉灶/.test(s)) return 'stove'
  if (/wardrobe|cabinet|cupboard|shelf|sideboard|dresser|counter|nightstand|柜|橱|书柜|餐边/.test(s)) return 'cabinet'
  if (/bed|床/.test(s)) return 'bed'
  if (/sofa|couch|lounge|armchair|沙发|单椅/.test(s)) return 'sofa'
  if (/chair|stool|椅|凳/.test(s)) return 'chair'
  if (/table|desk|桌|几/.test(s)) return 'table'
  if (/washer|washing|洗衣机/.test(s)) return 'washer'
  if (/fridge|refrigerator|oven|stove|冰箱|烤箱/.test(s)) return 'appliance'
  if (/\btv\b|television|电视|屏幕/.test(s)) return 'tv'
  return 'box'
}

const parseFurniture = (raw: any): PlanFurniture[] => {
  if (!raw) return []
  let arr: any = raw
  if (typeof raw === 'string') {
    try {
      arr = JSON.parse(raw)
    } catch {
      return []
    }
  }
  if (!Array.isArray(arr)) return []
  return arr.filter(
    (f: any) => f && typeof f === 'object' && Number.isFinite(Number(f.x)) && Number.isFinite(Number(f.y))
  )
}

/**
 * 往 buckets 里追加家具零件几何体（已烘焙世界矩阵与顶点色）
 */
export const collectFurnitureGeometries = (
  furnitureJson: any,
  frame: PlanFrame,
  buckets: FurnitureBuckets,
  collision?: CollisionSeg[]
): number => {
  const list = parseFurniture(furnitureJson)
  if (!list.length) return 0

  const setColor = (geo: any, color: any) => {
    const count = geo.attributes.position.count
    const arr = new Float32Array(count * 3)
    for (let i = 0; i < count; i++) {
      arr[i * 3] = color.r
      arr[i * 3 + 1] = color.g
      arr[i * 3 + 2] = color.b
    }
    geo.setAttribute('color', new THREE.BufferAttribute(arr, 3))
  }

  list.forEach((f) => {
    const fam = familyOf(f)
    const def = SIZE[fam] || SIZE.box
    let w = Number(f.w) > 0 ? Number(f.w) : def[0]
    let d = Number(f.d) > 0 ? Number(f.d) : def[1]
    let h = Number(f.h) > 0 ? Number(f.h) : def[2]
    // 平面 mm → 米；限幅避免脏数据把场景撑爆
    w = Math.min(Math.max(w, 200), 6000) / 1000
    d = Math.min(Math.max(d, 150), 6000) / 1000
    h = Math.min(Math.max(h, 30), fam === 'rug' ? 60 : 2400) / 1000

    const wx = frame.toX((Number(f.x) / 1000) * frame.ppm)
    const wz = frame.toZ((Number(f.y) / 1000) * frame.ppm)
    const rot = Number(f.rot) || 0
    const worldM = new THREE.Matrix4()
      .makeTranslation(wx, 0, wz)
      .multiply(new THREE.Matrix4().makeRotationY((-rot * Math.PI) / 180))

    const baseColor = parseColor(f.color, PALETTE[fam] ?? PALETTE.wood)

    /**
     * 添加一个以家具局部中心为基准的盒子
     * cx/cy/cz 都是「中心点」坐标，y 为离地高度
     */
    const addBox = (bucket: PartBucket, sx: number, sy: number, sz: number, cx: number, cy: number, cz: number, color: any = baseColor, ry = 0) => {
      const geo = new THREE.BoxGeometry(Math.max(sx, 0.01), Math.max(sy, 0.01), Math.max(sz, 0.01))
      const m = new THREE.Matrix4().makeTranslation(cx, cy, cz)
      if (ry) m.multiply(new THREE.Matrix4().makeRotationY(ry))
      const world = worldM.clone().multiply(m)
      geo.applyMatrix4(world)
      setColor(geo, color)
      buckets[bucket].push(geo)
    }
    const addSphere = (bucket: PartBucket, r: number, cx: number, cy: number, cz: number, color: any = baseColor) => {
      const geo = new THREE.SphereGeometry(r, 10, 8)
      const m = new THREE.Matrix4().makeTranslation(cx, cy, cz)
      geo.applyMatrix4(worldM.clone().multiply(m))
      setColor(geo, color)
      buckets[bucket].push(geo)
    }
    const addCylinder = (bucket: PartBucket, r: number, hh: number, cx: number, cy: number, cz: number, color: any = baseColor, rx = 0, rz = 0) => {
      const geo = new THREE.CylinderGeometry(r, r, hh, 14)
      let m = new THREE.Matrix4().makeTranslation(cx, cy, cz)
      if (rx) m = m.multiply(new THREE.Matrix4().makeRotationX(rx))
      if (rz) m = m.multiply(new THREE.Matrix4().makeRotationZ(rz))
      geo.applyMatrix4(worldM.clone().multiply(m))
      setColor(geo, color)
      buckets[bucket].push(geo)
    }

    const white = new THREE.Color(PALETTE.fabricLight)
    const wood = new THREE.Color(PALETTE.wood)
    const woodDark = new THREE.Color(PALETTE.woodDark)

    switch (fam) {
      case 'rug':
        addBox('soft', w, 0.02, d, 0, 0.012, 0, baseColor)
        break
      case 'bed': {
        addBox('semi', w, 0.26, d, 0, 0.16, 0, wood)
        addBox('soft', w * 0.94, 0.18, d * 0.9, 0, 0.36, 0.02, white)
        addBox('soft', w * 0.9, 0.08, d * 0.52, 0, 0.47, d * 0.16, new THREE.Color(PALETTE.fabricBlue))
        addBox('soft', w * 0.36, 0.1, 0.34, -w * 0.22, 0.5, -d * 0.32, white)
        addBox('soft', w * 0.36, 0.1, 0.34, w * 0.22, 0.5, -d * 0.32, white)
        addBox('semi', w, 0.5, 0.06, 0, 0.38, -d / 2 + 0.03, woodDark)
        break
      }
      case 'sofa': {
        addBox('soft', w, 0.34, d, 0, 0.2, 0, baseColor)
        const seats = Math.max(2, Math.round(w / 0.75))
        for (let i = 0; i < seats; i++) {
          const sw = (w - 0.12) / seats
          addBox('soft', sw - 0.05, 0.14, d * 0.62, -w / 2 + 0.06 + sw * (i + 0.5), 0.42, 0.06, baseColor)
        }
        addBox('soft', w, 0.42, 0.18, 0, 0.56, -d / 2 + 0.1, baseColor)
        addBox('soft', 0.16, 0.3, d, -w / 2 + 0.08, 0.48, 0, baseColor)
        addBox('soft', 0.16, 0.3, d, w / 2 - 0.08, 0.48, 0, baseColor)
        break
      }
      case 'chair': {
        addBox('semi', 0.42, 0.06, 0.42, 0, 0.45, 0, baseColor)
        for (const sx of [-0.18, 0.18]) for (const sz of [-0.18, 0.18]) addBox('semi', 0.045, 0.44, 0.045, sx, 0.22, sz, woodDark)
        addBox('semi', 0.42, h * 0.48, 0.05, 0, 0.45 + h * 0.24, -0.19, baseColor)
        break
      }
      case 'table': {
        addBox('semi', w, 0.06, d, 0, h, 0, baseColor)
        for (const sx of [-1, 1]) for (const sz of [-1, 1]) addBox('semi', 0.06, h, 0.06, sx * (w / 2 - 0.08), h / 2, sz * (d / 2 - 0.08), woodDark)
        break
      }
      case 'cabinet': {
        // 柜体 + 踢脚 + 台面 + 对开门缝与拉手，避免单一“纸箱块”
        const plinth = Math.min(0.08, h * 0.08)
        addBox('semi', w * 0.96, plinth, d * 0.9, 0, plinth / 2, 0, woodDark)
        addBox('semi', w, h - plinth, d, 0, plinth + (h - plinth) / 2, 0, baseColor)
        addBox('semi', w * 1.02, 0.035, d * 1.04, 0, h + 0.008, 0, woodDark)
        if (h > 0.7) {
          const doors = w > 1.2 ? 2 : 1
          for (let i = 0; i < doors; i++) {
            const dw = (w * 0.92 - 0.02 * (doors - 1)) / doors
            const cx = -w * 0.46 + dw / 2 + i * (dw + 0.02)
            addBox('semi', dw, h * 0.82 - plinth, 0.022, cx, plinth + (h * 0.82 - plinth) / 2, d / 2 + 0.011, baseColor)
            const hx = doors === 2 ? cx + (i === 0 ? dw / 2 - 0.06 : -dw / 2 + 0.06) : cx + dw / 2 - 0.06
            addBox('metal', 0.022, h * 0.16, 0.028, hx, plinth + (h * 0.82 - plinth) / 2, d / 2 + 0.03, new THREE.Color(PALETTE.metal))
          }
        }
        break
      }
      case 'tv': {
        const sh = Math.min(h, 760) / 1000
        addBox('hard', w, sh, 0.05, 0, 0.34 + sh / 2, 0, new THREE.Color(PALETTE.screen))
        addBox('metal', 0.16, 0.32, 0.12, 0, 0.18, 0, new THREE.Color(PALETTE.metal))
        addBox('metal', w * 0.5, 0.04, 0.26, 0, 0.02, 0, new THREE.Color(PALETTE.metal))
        break
      }
      case 'toilet': {
        addBox('hard', w * 0.62, 0.38, d * 0.62, 0, 0.2, 0.06, new THREE.Color(PALETTE.ceramic))
        addBox('hard', w * 0.86, 0.4, 0.18, 0, 0.5, -d / 2 + 0.1, new THREE.Color(PALETTE.ceramic))
        addBox('hard', w * 0.68, 0.05, d * 0.7, 0, 0.42, 0.1, white)
        break
      }
      case 'sink': {
        addBox('semi', w, 0.72, d * 0.86, 0, 0.36, 0, wood)
        addBox('hard', w, 0.06, d, 0, 0.85, 0, new THREE.Color(PALETTE.ceramic))
        addBox('hard', w * 0.62, 0.06, d * 0.6, 0, 0.88, 0.02, new THREE.Color(PALETTE.water))
        addCylinder('metal', 0.018, 0.22, 0, 1.0, -d * 0.22, new THREE.Color(PALETTE.metal))
        break
      }
      case 'bathtub':
        addBox('hard', w, 0.55, d, 0, 0.275, 0, new THREE.Color(PALETTE.ceramic))
        addBox('hard', w * 0.84, 0.04, d * 0.76, 0, 0.56, 0, new THREE.Color(PALETTE.water))
        break
      case 'shower': {
        addBox('hard', w, 0.06, d, 0, 0.03, 0, new THREE.Color(PALETTE.ceramic))
        addBox('glass', 0.025, h * 0.92, d, w / 2 - 0.02, 0.06 + (h * 0.92) / 2, 0, new THREE.Color(0xbfe3ff))
        addBox('metal', 0.04, h * 0.95, 0.04, w / 2 - 0.02, 0.06 + (h * 0.95) / 2, -d / 2 + 0.02, new THREE.Color(PALETTE.metal))
        break
      }
      case 'plant': {
        addCylinder('semi', Math.min(w, 0.32) * 0.36, 0.34, 0, 0.17, 0, woodDark)
        const green = new THREE.Color(PALETTE.green)
        const greenDark = new THREE.Color(PALETTE.greenDark)
        const r = Math.min(Math.max(w, d), 0.7) * 0.34
        addSphere('soft', r, 0, 0.56, 0, green)
        addSphere('soft', r * 0.78, -r * 0.5, 0.78, r * 0.28, greenDark)
        addSphere('soft', r * 0.72, r * 0.46, 0.84, -r * 0.22, green)
        break
      }
      case 'washer': {
        addBox('hard', w, h, d, 0, h / 2, 0, new THREE.Color(PALETTE.appliance))
        addCylinder('metal', Math.min(w, d) * 0.3, 0.03, 0, h * 0.5, d / 2 + 0.012, new THREE.Color(0x8e99a8), Math.PI / 2)
        break
      }
      case 'appliance':
        addBox('hard', w, h, d, 0, h / 2, 0, new THREE.Color(PALETTE.appliance))
        break
      case 'fridge': {
        addBox('hard', w, h, d, 0, h / 2, 0, new THREE.Color(0xd5dbe3))
        addBox('metal', w * 0.94, 0.02, 0.02, 0, h * 0.62, d / 2 + 0.01, new THREE.Color(0x7c8695))
        addBox('metal', 0.035, h * 0.3, 0.04, w * 0.34, h * 0.68, d / 2 + 0.02, new THREE.Color(PALETTE.metal))
        addBox('metal', 0.035, h * 0.24, 0.04, w * 0.34, h * 0.3, d / 2 + 0.02, new THREE.Color(PALETTE.metal))
        break
      }
      case 'stove': {
        addBox('semi', w, 0.78, d, 0, 0.39, 0, new THREE.Color(0xe4e7eb))
        addBox('hard', w, 0.05, d, 0, 0.84, 0, new THREE.Color(0x2e3540))
        for (const sx of [-0.24, 0.24]) {
          addCylinder('metal', Math.min(w, d) * 0.13, 0.02, sx, 0.875, 0, new THREE.Color(0x4a5360))
          addCylinder('hard', Math.min(w, d) * 0.07, 0.025, sx, 0.885, 0, new THREE.Color(0x1f2530))
        }
        addBox('hard', w * 0.78, 0.3, 0.03, 0, 0.46, d / 2 + 0.016, new THREE.Color(0x3b424d))
        addBox('metal', w * 0.42, 0.025, 0.035, 0, 0.64, d / 2 + 0.028, new THREE.Color(PALETTE.metal))
        break
      }
      case 'lamp': {
        const baseR = Math.min(w, d, 0.36) * 0.3
        addCylinder('metal', baseR, 0.03, 0, 0.015, 0, new THREE.Color(PALETTE.metal))
        addCylinder('metal', 0.018, h * 0.72, 0, 0.03 + (h * 0.72) / 2, 0, new THREE.Color(PALETTE.metal))
        addCylinder('soft', Math.min(w, d, 0.38) * 0.42, h * 0.2, 0, h * 0.86, 0, new THREE.Color(0xf4e6c8))
        addCylinder('soft', Math.min(w, d, 0.38) * 0.24, h * 0.2, 0, h * 0.86, 0, new THREE.Color(0xfff2d8))
        break
      }
      default:
        addBox('semi', w, h, d, 0, h / 2, 0, baseColor)
    }

    // 体量较大的家具加入步行碰撞（地毯、绿植除外）
    if (collision && !['rug', 'plant', 'chair'].includes(fam)) {
      const hw = w / 2
      const hd = d / 2
      const cs = Math.cos((-rot * Math.PI) / 180)
      const sn = Math.sin((-rot * Math.PI) / 180)
      const corners = [
        [-hw, -hd],
        [hw, -hd],
        [hw, hd],
        [-hw, hd]
      ].map(([x, z]) => ({
        x: wx + x * cs + z * sn,
        z: wz - x * sn + z * cs
      }))
      for (let i = 0; i < 4; i++) {
        const a = corners[i]
        const b = corners[(i + 1) % 4]
        collision.push({ x1: a.x, z1: a.z, x2: b.x, z2: b.z, half: 0.04 })
      }
    }
  })

  return list.length
}