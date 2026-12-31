/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 办公家具 GLB 套件加载（CC0-1.0，来源 3dassets.dev "Downtown Office Interiors"）
 *
 * - 仅在「办公」风格 / 内置办公演示场景按需懒加载，家居场景不会请求；
 * - 加载后把每个模型的网格按共享材质名（carcass/surface/dark/metal/soft/accent/glass）
 *   合并为少量几何体并缓存，实例摆放后再整体按材质合并，整个楼层家具只有 7 个 draw call；
 * - 不加载动画与模型自带材质，统一替换为本项目程序化 PBR 材质，保证风格一致、内存可控。
 */
import { THREE, GLTFLoader, mergeGeometries, loadThreeKit } from './three'
import type { CollisionSeg } from './internal'

export interface OfficeKitPart {
  material: string
  geometry: any
  triangles: number
}

export interface OfficeKitModel {
  key: string
  title: string
  width: number
  height: number
  depth: number
  triangles: number
  parts: OfficeKitPart[]
}

export interface OfficeKit {
  models: Record<string, OfficeKitModel>
  bytes: number
  triangles: number
}

export interface OfficePlacement {
  model: string
  /** 3D 米坐标（放置点 = 模型原点，模型自身以底面中心为原点） */
  x: number
  z: number
  /** 绕 Y 轴旋转（弧度） */
  rot?: number
  scale?: number
  /** 抬升高度（米），默认 0 */
  y?: number
  /** 覆盖碰撞半宽/半深（米），默认按模型尺寸 */
  collide?: boolean
}

const MATERIAL_KEYS = ['carcass', 'surface', 'dark', 'metal', 'soft', 'accent', 'glass']
const KNOWN_MATERIALS = new Set(MATERIAL_KEYS)

const baseUrl = () => {
  const b = String((import.meta as any)?.env?.BASE_URL || '/')
  return `${b.endsWith('/') ? b : `${b}/`}twin-models/office/`
}

/** 把一个 Mesh 的索引几何体烘焙成独立 Float32 position + normal 几何体（世界矩阵已应用） */
const bakeMeshGeometry = (mesh: any): any => {
  const src = mesh.geometry
  if (!src?.attributes?.position) return null
  const pos = src.attributes.position
  const nor = src.attributes.normal
  const index = src.index
  const triCount = index ? index.count / 3 : pos.count / 3
  if (!Number.isFinite(triCount) || triCount <= 0) return null
  const out = new Float32Array(Math.floor(triCount) * 9)
  const outN = new Float32Array(Math.floor(triCount) * 9)
  const v = new THREE.Vector3()
  const n = new THREE.Vector3()
  const normalMat = new THREE.Matrix3().getNormalMatrix(mesh.matrixWorld)
  let o = 0
  for (let i = 0; i < Math.floor(triCount) * 3; i++) {
    const vi = index ? index.getX(i) : i
    v.set(pos.getX(vi), pos.getY(vi), pos.getZ(vi)).applyMatrix4(mesh.matrixWorld)
    out[o] = v.x
    out[o + 1] = v.y
    out[o + 2] = v.z
    if (nor) {
      n.set(nor.getX(vi), nor.getY(vi), nor.getZ(vi)).applyMatrix3(normalMat).normalize()
    } else {
      n.set(0, 1, 0)
    }
    outN[o] = n.x
    outN[o + 1] = n.y
    outN[o + 2] = n.z
    o += 3
  }
  const geo = new THREE.BufferGeometry()
  geo.setAttribute('position', new THREE.BufferAttribute(out, 3))
  geo.setAttribute('normal', new THREE.BufferAttribute(outN, 3))
  geo.computeBoundingBox()
  geo.computeBoundingSphere()
  return geo
}

const parseModel = (loader: any, key: string, meta: any, buffer: ArrayBuffer): OfficeKitModel => {
  return new Promise((resolve, reject) => {
    loader.parse(
      buffer,
      '',
      (gltf: any) => {
        try {
          const root = gltf.scene || gltf.scenes?.[0]
          if (!root) return reject(new Error('GLB 空场景'))
          root.updateMatrixWorld(true)
          const buckets: Record<string, any[]> = {}
          let triangles = 0
          root.traverse((obj: any) => {
            if (!obj.isMesh || !obj.geometry) return
            const rawName = String(obj.material?.name || 'carcass').toLowerCase()
            const matName = KNOWN_MATERIALS.has(rawName) ? rawName : 'carcass'
            const geo = bakeMeshGeometry(obj)
            if (!geo) return
            triangles += Math.round(geo.attributes.position.count / 3)
            ;(buckets[matName] ||= []).push(geo)
          })
          const parts: OfficeKitPart[] = []
          for (const mat of MATERIAL_KEYS) {
            const list = buckets[mat]
            if (!list?.length) continue
            let merged: any
            if (list.length === 1) merged = list[0]
            else {
              merged = mergeGeometries(list)
              for (const g of list) g.dispose?.()
            }
            if (!merged) continue
            merged.computeBoundingBox()
            merged.computeBoundingSphere()
            parts.push({ material: mat, geometry: merged, triangles: Math.round(merged.attributes.position.count / 3) })
          }
          const size = meta.sizeMeters || [1, 1, 1]
          resolve({
            key,
            title: String(meta.title || key),
            width: Number(size[0]) || 1,
            height: Number(size[1]) || 1,
            depth: Number(size[2]) || 1,
            triangles,
            parts
          })
        } catch (err) {
          reject(err)
        }
      },
      (err: any) => reject(err instanceof Error ? err : new Error(String(err)))
    )
  })
}

let kitPromise: Promise<OfficeKit> | null = null
let loadedKit: OfficeKit | null = null

export const loadOfficeKit = async (): Promise<OfficeKit> => {
  if (kitPromise) return kitPromise
  kitPromise = (async () => {
    await loadThreeKit()
    const loader = new GLTFLoader()
    const base = baseUrl()
    const res = await fetch(`${base}manifest.json`, { credentials: 'omit' })
    if (!res.ok) throw new Error(`办公家具清单加载失败（HTTP ${res.status}）`)
    const manifest = await res.json()
    const entries = Object.entries(manifest?.models || {}) as Array<[string, any]>
    if (!entries.length) throw new Error('办公家具清单为空')
    const models: Record<string, OfficeKitModel> = {}
    let bytes = 0
    let triangles = 0
    await Promise.all(
      entries.map(async ([key, meta]) => {
        const file = String(meta?.file || `${key}.glb`)
        const r = await fetch(`${base}${file}`, { credentials: 'omit' })
        if (!r.ok) throw new Error(`模型 ${key} 加载失败（HTTP ${r.status}）`)
        const buf = await r.arrayBuffer()
        bytes += buf.byteLength
        const m = await parseModel(loader, key, meta, buf)
        models[key] = m
        triangles += m.triangles
      })
    )
    const kit = { models, bytes, triangles }
    loadedKit = kit
    return kit
  })()
  kitPromise.catch(() => {
    kitPromise = null
  })
  return kitPromise
}

export const resetOfficeKitCache = () => {
  kitPromise = null
  loadedKit = null
}

/** 已加载的办公套件（同步读取；未加载返回 null） */
export const loadedOfficeKit = (): OfficeKit | null => loadedKit

/**
 * 把一批摆放实例烘焙为「每个共享材质一个合并几何体」
 * 返回 material → geometry[]（由 geometry.ts 统一 merge + 赋材质）
 */
export const collectOfficeKitGeometries = (
  kit: OfficeKit,
  placements: OfficePlacement[],
  out: Record<string, any[]>,
  collision?: CollisionSeg[]
): number => {
  let placed = 0
  for (const p of placements) {
    const model = kit.models[p.model]
    if (!model) continue
    const s = Number(p.scale) > 0 ? Number(p.scale) : 1
    const rot = Number(p.rot) || 0
    const m = new THREE.Matrix4()
      .makeTranslation(p.x, Number(p.y) || 0, p.z)
      .multiply(new THREE.Matrix4().makeRotationY(rot))
      .multiply(new THREE.Matrix4().makeScale(s, s, s))
    for (const part of model.parts) {
      const geo = part.geometry.clone()
      geo.applyMatrix4(m)
      ;(out[part.material] ||= []).push(geo)
    }
    placed++

    // 大件家具加入漫游碰撞（椅子/小摆件不计，避免走廊被卡死）
    const noCollide = /chair|stool|lamp|light|art|planter|screen/i.test(p.model)
    if (collision && p.collide !== false && !noCollide) {
      const hw = (model.width * s) / 2
      const hd = (model.depth * s) / 2
      const cs = Math.cos(rot)
      const sn = Math.sin(rot)
      const corners = [
        [-hw, -hd],
        [hw, -hd],
        [hw, hd],
        [-hw, hd]
      ].map(([x, z]) => ({ x: p.x + x * cs + z * sn, z: p.z - x * sn + z * cs }))
      for (let i = 0; i < 4; i++) {
        const a = corners[i]
        const b = corners[(i + 1) % 4]
        collision.push({ x1: a.x, z1: a.z, x2: b.x, z2: b.z, half: 0.04 })
      }
    }
  }
  return placed
}

export const officeKitSummary = (kit: OfficeKit) => ({
  models: Object.keys(kit.models).length,
  bytes: kit.bytes,
  triangles: kit.triangles
})

export { MATERIAL_KEYS }