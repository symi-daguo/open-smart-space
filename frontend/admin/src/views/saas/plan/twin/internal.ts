/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 孪生模块内部类型：几何构建结果、材质库、标记装置（marker rig）
 */
import type { TwinManifest } from './types'

export interface TwinMaterialLib {
  textures: any[]
  materials: any[]
  woodTex: any
  tileTex: any
  haloMap: any
  airflowMap: any
  curtainMap: any
  floorWood: any
  floorTile: any
  floorCarpet: any
  slab: any
  wall: any
  wallAccent: any
  wallCap: any
  skirting: any
  ceilingPad: any
  duct: any
  ductInsulated: any
  pipeBlue: any
  pipeOrange: any
  pipeRed: any
  cableTray: any
  lightPanel: any
  ventDark: any
  flowMap: any
  ceilingFlow: any
  office: Record<string, any>
  serverBody: any
  serverPanel: any
  ledBlue: any
  ledGreen: any
  furnSoft: any
  furnSemi: any
  furnHard: any
  furnGlass: any
  furnMetal: any
  glass: any
  doorWood: any
  frameDark: any
  deviceBase: any
  deviceDark: any
  ringBase: any
  ringFocus: any
  ringAlert: any
  rugMat: any
  shadowMat: any
  dispose: () => void
}

export interface CollisionSeg {
  x1: number
  z1: number
  x2: number
  z2: number
  /** 墙体半厚 */
  half: number
}

export interface RoomInfo {
  roomId: string
  nodeId: string
  name: string
  areaSqm: number
  color: string
  centerX: number
  centerZ: number
  span: number
  tint: any | null
  label: any | null
  nodeGroup: any | null
}

export interface MarkerRig {
  nodeId: string
  itemId: string | null
  name: string
  adapter: string
  system: string
  /** 以地面点为原点的组，name = manifest 的 mesh_node */
  group: any
  /** 不可见拾取球（可显示材质的 colorWrite=false） */
  pick: any
  /** 世界坐标（y 为地面） */
  pos: any
  /** 标记主体（dim / 隐藏时整体控制） */
  core: any | null
  /** 特效中心（世界坐标，y 为光晕高度） */
  center: any
  glowMat: any | null
  halo: any | null
  haloBaseSize: number
  ring: any
  focusRing: any
  alertRing: any | null
  cone: any | null
  airflow: { group: any; planes: any[]; mat: any } | null
  curtain: any | null
  fromGlb: boolean
  /** 供场景临时切换可见性 */
  userVisible: boolean
}

export interface TwinPathRig {
  id: string
  mesh: any
  mat: any
  style: 'static' | 'flow' | 'pulse'
  sourceEntity?: string | null
}

export interface BoundsInfo {
  minX: number
  maxX: number
  minZ: number
  maxZ: number
  width: number
  depth: number
  height: number
}

export interface PlanSceneData {
  root: any
  wallsGroup: any
  furnitureGroup: any
  labelsGroup: any
  pathsGroup: any
  markers: Map<string, MarkerRig>
  pickables: any[]
  rooms: RoomInfo[]
  collision: CollisionSeg[]
  bounds: BoundsInfo
  wallHeight: number
  cutHeight: number
  paths: TwinPathRig[]
  extraDispose: Array<() => void>
  ceilingGroup?: any
  ceilingFlow?: { mat: any; map: any; speed: number } | null
  ceilingLightMat?: any | null
  style?: 'home' | 'office'
}

export interface BuildPlanSceneInput {
  manifest: TwinManifest
  floorplan: any
  rooms: any[]
  items: any[]
  walls: any[]
  itemRoom: Map<string, string>
  /** nodeId → 子系统 id */
  systems: Record<string, string>
  lib: TwinMaterialLib
  /** 导出 GLB 用：纯色材质、无特效、节点独立命名 */
  exportMode?: boolean
  /** 覆盖全局墙高（米） */
  wallHeight?: number
  /** 场景风格（决定地面材质、自动家具与顶部机电表现） */
  style?: 'home' | 'office'
  /** 办公家具 GLB 套件（已加载时使用；未加载则自动降级为程序化家具） */
  officeKit?: any
  /** 设备造型偏好（itemId 或 adapter → deviceModels.ts 中的造型 id） */
  deviceModels?: Record<string, string>
}