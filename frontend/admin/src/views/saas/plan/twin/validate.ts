/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * TwinManifest 0.2.0 运行时校验（导入 twin.json 时使用）
 *
 * 与 docs/ha-digital-twin/schemas/twin-manifest.schema.json 对齐：
 *  - 致命问题（版本不符 / 缺必填 / 无 overview 相机）→ manifest = null + error；
 *  - 可选数组里的非法条目 → 剔除并记 warn，场景仍可加载，错误定位到字段路径。
 */
import { adapterEnum } from './manifest'
import type { TwinAdapter, TwinBinding, TwinCamera, TwinDiagnostic, TwinManifest, TwinNode, TwinRoom } from './types'

const SLUG_RE = /^[a-z0-9][a-z0-9_-]{0,63}$/
const HEX_RE = /^#[0-9a-fA-F]{6}$/
const ENTITY_RE = /^[a-z_]+\.[a-z0-9_]+$/
const SERVICE_RE = /^[a-z_]+\.[a-z_]+$/

const isVec3 = (v: any): boolean =>
  Array.isArray(v) && v.length === 3 && v.every((n) => typeof n === 'number' && Number.isFinite(n))

const isHex = (v: any): boolean => typeof v === 'string' && HEX_RE.test(v)

export const validateTwinManifest = (
  raw: any
): { manifest: TwinManifest | null; diagnostics: TwinDiagnostic[] } => {
  const diags: TwinDiagnostic[] = []
  const err = (path: string, message: string) => diags.push({ level: 'error', path, message })
  const warn = (path: string, message: string) => diags.push({ level: 'warn', path, message })

  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
    err('$', '不是合法的 JSON 对象')
    return { manifest: null, diagnostics: diags }
  }
  if (raw.schema_version !== '0.2.0') {
    err('schema_version', `仅支持 schema_version 0.2.0，当前为 ${String(raw.schema_version)}`)
    return { manifest: null, diagnostics: diags }
  }
  if (typeof raw.id !== 'string' || !SLUG_RE.test(raw.id)) err('id', 'id 需匹配 ^[a-z0-9][a-z0-9_-]{0,63}$')
  if (typeof raw.name !== 'string' || !raw.name.trim()) err('name', 'name 必填')
  if (raw.units !== 'metric' && raw.units !== 'imperial') err('units', 'units 仅支持 metric / imperial')

  const scene = raw.scene
  if (!scene || typeof scene !== 'object') {
    err('scene', 'scene 必填')
  } else {
    if (typeof scene.glb !== 'string' || !scene.glb || /^(https?:)?\/\//.test(scene.glb) || scene.glb.includes('..')) {
      err('scene.glb', 'scene.glb 必须是相对路径，禁止外链与 ..')
    }
    if (scene.up_axis !== 'Y') err('scene.up_axis', 'scene.up_axis 固定为 Y')
    if (scene.unit !== 'm') err('scene.unit', 'scene.unit 固定为 m')
    if (typeof scene.scale !== 'number' || !(scene.scale > 0)) err('scene.scale', 'scene.scale 必须为正数')
    if (scene.background != null && !isHex(scene.background)) err('scene.background', '背景色需为 #RRGGBB')
  }

  const cameras: TwinCamera[] = []
  if (!Array.isArray(raw.cameras) || raw.cameras.length === 0) {
    err('cameras', '至少需要一个相机')
  } else {
    raw.cameras.forEach((c: any, i: number) => {
      if (!c || typeof c !== 'object') {
        warn(`cameras[${i}]`, '相机项不是对象，已忽略')
        return
      }
      if (typeof c.id !== 'string' || !SLUG_RE.test(c.id)) {
        warn(`cameras[${i}].id`, 'id 不合法，已忽略该相机')
        return
      }
      if (!isVec3(c.position) || !isVec3(c.target)) {
        warn(`cameras[${i}]`, 'position/target 需为三元数字数组，已忽略该相机')
        return
      }
      const zoom = Number(c.zoom)
      cameras.push({
        id: c.id,
        name: String(c.name || c.id).slice(0, 80),
        position: c.position,
        target: c.target,
        zoom: Number.isFinite(zoom) ? Math.min(10, Math.max(0.2, zoom)) : 1,
        room_id: typeof c.room_id === 'string' ? c.room_id : null
      })
    })
    if (!cameras.some((c) => c.id === 'overview')) err('cameras', '缺少 id=overview 的相机')
  }

  const rooms: TwinRoom[] = []
  const roomIds = new Set<string>()
  if (Array.isArray(raw.rooms)) {
    raw.rooms.forEach((r: any, i: number) => {
      if (!r || typeof r !== 'object' || typeof r.id !== 'string' || !SLUG_RE.test(r.id)) {
        warn(`rooms[${i}]`, '房间 id 不合法，已忽略')
        return
      }
      if (roomIds.has(r.id)) {
        warn(`rooms[${i}].id`, '房间 id 重复，已忽略')
        return
      }
      roomIds.add(r.id)
      const room: TwinRoom = { id: r.id, name: String(r.name || r.id).slice(0, 80) }
      if (typeof r.floor_id === 'string') room.floor_id = r.floor_id
      if (typeof r.area_m2 === 'number' && r.area_m2 > 0) room.area_m2 = r.area_m2
      if (typeof r.camera_id === 'string') room.camera_id = r.camera_id
      if (isHex(r.color)) room.color = r.color
      rooms.push(room)
    })
  }

  const nodes: TwinNode[] = []
  const nodeIds = new Set<string>()
  if (!Array.isArray(raw.nodes) || raw.nodes.length === 0) {
    err('nodes', '至少需要一个节点')
  } else {
    raw.nodes.forEach((n: any, i: number) => {
      if (!n || typeof n !== 'object') {
        warn(`nodes[${i}]`, '节点不是对象，已忽略')
        return
      }
      if (typeof n.id !== 'string' || !SLUG_RE.test(n.id)) {
        warn(`nodes[${i}].id`, 'id 不合法，已忽略')
        return
      }
      if (nodeIds.has(n.id)) {
        warn(`nodes[${i}].id`, '节点 id 重复，已忽略')
        return
      }
      if (typeof n.mesh_node !== 'string' || !n.mesh_node) {
        warn(`nodes[${i}].mesh_node`, '缺少 mesh_node，已忽略')
        return
      }
      if (!['device', 'room', 'marker'].includes(n.kind)) {
        warn(`nodes[${i}].kind`, 'kind 仅支持 device/room/marker，已忽略')
        return
      }
      nodeIds.add(n.id)
      const node: TwinNode = {
        id: n.id,
        name: String(n.name || n.id).slice(0, 120),
        mesh_node: String(n.mesh_node).slice(0, 200),
        kind: n.kind
      }
      if (typeof n.room_id === 'string' && (roomIds.size === 0 || roomIds.has(n.room_id))) {
        node.room_id = n.room_id
      }
      if (Array.isArray(n.tags)) {
        node.tags = n.tags.filter((t: any) => typeof t === 'string' && /^[a-z0-9][a-z0-9_-]{0,31}$/.test(t))
      }
      if (typeof n.pick_radius === 'number' && n.pick_radius > 0) node.pick_radius = n.pick_radius
      nodes.push(node)
    })
  }

  const bindings: TwinBinding[] = []
  if (Array.isArray(raw.bindings)) {
    raw.bindings.forEach((b: any, i: number) => {
      if (!b || typeof b !== 'object') return
      if (typeof b.id !== 'string' || !SLUG_RE.test(b.id)) {
        warn(`bindings[${i}].id`, '绑定 id 不合法，已忽略')
        return
      }
      if (!nodeIds.has(b.node_id)) {
        warn(`bindings[${i}].node_id`, `节点 ${String(b.node_id)} 不存在，已忽略该绑定`)
        return
      }
      if (typeof b.entity_id !== 'string' || !ENTITY_RE.test(b.entity_id)) {
        warn(`bindings[${i}].entity_id`, 'entity_id 需匹配 domain.object_id，已忽略')
        return
      }
      if (!adapterEnum.includes(b.adapter as TwinAdapter)) {
        warn(`bindings[${i}].adapter`, `不支持的适配器 ${String(b.adapter)}，已忽略`)
        return
      }
      bindings.push({
        id: b.id,
        node_id: b.node_id,
        entity_id: b.entity_id,
        adapter: b.adapter,
        options: b.options && typeof b.options === 'object' && !Array.isArray(b.options) ? { ...b.options } : {}
      })
    })
  }

  const actions: any[] = []
  if (Array.isArray(raw.actions)) {
    raw.actions.forEach((a: any, i: number) => {
      if (!a || typeof a !== 'object') return
      if (typeof a.id !== 'string' || !SLUG_RE.test(a.id)) {
        warn(`actions[${i}].id`, '动作 id 不合法，已忽略')
        return
      }
      if (typeof a.service !== 'string' || !SERVICE_RE.test(a.service)) {
        warn(`actions[${i}].service`, 'service 需为 domain.service 形式，已忽略')
        return
      }
      if (!['tap', 'long_press', 'double_tap', 'button'].includes(a.trigger)) {
        warn(`actions[${i}].trigger`, 'trigger 不合法，已忽略')
        return
      }
      if (a.trigger !== 'button' && !nodeIds.has(a.node_id)) {
        warn(`actions[${i}].node_id`, '动作引用的节点不存在，已忽略')
        return
      }
      actions.push({
        id: a.id,
        label: String(a.label || a.id).slice(0, 80),
        icon: typeof a.icon === 'string' ? a.icon.slice(0, 64) : undefined,
        node_id: typeof a.node_id === 'string' ? a.node_id : undefined,
        trigger: a.trigger,
        service: a.service,
        target: a.target && typeof a.target === 'object' ? a.target : undefined,
        data: a.data && typeof a.data === 'object' ? a.data : {},
        confirm: Boolean(a.confirm)
      })
    })
  }

  const paths: any[] = []
  if (Array.isArray(raw.paths)) {
    raw.paths.forEach((p: any, i: number) => {
      if (!p || typeof p !== 'object' || typeof p.id !== 'string' || !SLUG_RE.test(p.id)) {
        warn(`paths[${i}].id`, '路径 id 不合法，已忽略')
        return
      }
      if (!Array.isArray(p.points) || p.points.length < 2 || !p.points.every(isVec3)) {
        warn(`paths[${i}].points`, '路径至少需要 2 个三维点，已忽略')
        return
      }
      paths.push({
        id: p.id,
        name: typeof p.name === 'string' ? p.name.slice(0, 80) : undefined,
        points: p.points,
        source_entity:
          typeof p.source_entity === 'string' && ENTITY_RE.test(p.source_entity) ? p.source_entity : undefined,
        color: isHex(p.color) ? p.color : undefined,
        style: p.style === 'flow' || p.style === 'pulse' ? p.style : 'static',
        visible: p.visible !== false
      })
    })
  }

  if (diags.some((d) => d.level === 'error')) {
    return { manifest: null, diagnostics: diags }
  }

  const floorList: any[] = []
  if (Array.isArray(raw.floors)) {
    raw.floors.forEach((f: any, i: number) => {
      if (f && typeof f.id === 'string' && SLUG_RE.test(f.id) && typeof f.name === 'string') {
        floorList.push({
          id: f.id,
          name: f.name.slice(0, 80),
          level: Math.max(1, Math.min(99, Number(f.level) || i + 1)),
          visible_by_default: f.visible_by_default !== false
        })
      }
    })
  }

  const ui = raw.ui && typeof raw.ui === 'object' && !Array.isArray(raw.ui) ? { ...raw.ui } : undefined
  if (ui) {
    if (ui.modules && !Array.isArray(ui.modules)) delete ui.modules
    if (ui.subsystems && !Array.isArray(ui.subsystems)) delete ui.subsystems
  }

  const manifest: TwinManifest = {
    schema_version: '0.2.0',
    id: raw.id,
    name: raw.name,
    description: typeof raw.description === 'string' ? raw.description.slice(0, 1000) : undefined,
    units: raw.units,
    scene: {
      glb: scene.glb,
      up_axis: 'Y',
      unit: 'm',
      scale: Number(scene.scale),
      background: isHex(scene.background) ? scene.background : undefined
    },
    cameras,
    floors: floorList.length ? floorList : undefined,
    ui,
    rooms,
    nodes,
    bindings,
    actions,
    paths,
    theme:
      raw.theme && typeof raw.theme === 'object'
        ? {
            accent: isHex(raw.theme.accent) ? raw.theme.accent : undefined,
            warm: isHex(raw.theme.warm) ? raw.theme.warm : undefined
          }
        : undefined
  }

  return { manifest, diagnostics: diags }
}