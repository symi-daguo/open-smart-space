/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 3D 数字孪生（Twin）数据契约
 *
 * 与 docs/ha-digital-twin/schemas/twin-manifest.schema.json（schema 0.2.0）保持一致：
 *  - 几何由场景模型（GLB）承载，语义绑定由 TwinManifest 承载；
 *  - 没有现成 GLB 时，项目会根据方案设计器数据（房间/墙体/点位/家具）自动生成
 *    一份等价的双子星场景，并生成对应的 TwinManifest —— 零素材即可体验；
 *  - 导入/导出的 twin.json 与 schema 0.2.0 兼容，不引入任何私有字段到必填项。
 */

export type TwinVec3 = [number, number, number]

export interface TwinFloor {
  id: string
  name: string
  level: number
  visible_by_default?: boolean
}

export interface TwinCamera {
  id: string
  name: string
  position: TwinVec3
  target: TwinVec3
  zoom: number
  room_id?: string | null
}

export interface TwinRoom {
  id: string
  name: string
  floor_id?: string
  area_m2?: number
  camera_id?: string
  color?: string
}

export type TwinNodeKind = 'device' | 'room' | 'marker'

export interface TwinNode {
  id: string
  name: string
  mesh_node: string
  room_id?: string
  kind: TwinNodeKind
  tags?: string[]
  pick_radius?: number
}

export type TwinAdapter =
  | 'light'
  | 'switch'
  | 'cover'
  | 'climate'
  | 'sensor'
  | 'binary_sensor'
  | 'lock'
  | 'fan'
  | 'camera'
  | 'valve'
  | 'media_player'
  | 'scene'
  | 'script'
  | 'button'

export interface TwinBinding {
  id: string
  node_id: string
  entity_id: string
  adapter: TwinAdapter
  options?: Record<string, any>
}

export type TwinActionTrigger = 'tap' | 'long_press' | 'double_tap' | 'button'

export interface TwinAction {
  id: string
  label: string
  icon?: string
  node_id?: string
  trigger: TwinActionTrigger
  service: string
  target?: {
    entity_id?: string | string[]
    area_id?: string | string[]
    device_id?: string | string[]
  }
  data?: Record<string, any>
  confirm?: boolean
}

export interface TwinPath {
  id: string
  name?: string
  points: TwinVec3[]
  source_entity?: string
  color?: string
  style?: 'static' | 'flow' | 'pulse'
  visible?: boolean
}

export interface TwinUi {
  default_floor_id?: string
  default_camera_id?: string
  theme?: 'auto' | 'light' | 'dark'
  show_room_labels?: boolean
  room_tint?: boolean
  modules?: string[]
  subsystems?: string[]
}

export interface TwinManifest {
  schema_version: '0.2.0'
  id: string
  name: string
  description?: string
  units: 'metric' | 'imperial'
  scene: {
    glb: string
    up_axis: 'Y'
    unit: 'm'
    scale: number
    background?: string
  }
  cameras: TwinCamera[]
  floors?: TwinFloor[]
  ui?: TwinUi
  rooms?: TwinRoom[]
  nodes: TwinNode[]
  bindings?: TwinBinding[]
  actions?: TwinAction[]
  paths?: TwinPath[]
  theme?: {
    accent?: string
    warm?: string
  }
}

export interface TwinDiagnostic {
  level: 'error' | 'warn' | 'info'
  path: string
  message: string
}