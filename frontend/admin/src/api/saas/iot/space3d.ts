/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 3D 空间包（v1.0.14）前端接口封装
 *
 * 契约来源：实施方案 §5。后端并行开发中，字段以本文件类型为准；
 * 所有请求自动携带 Bearer 令牌与租户头。
 */

// ============ 类型 ============

export interface Space3dStats {
  objectCount?: number
  roomCount?: number
  zoneCount?: number
  sceneCount?: number
  modelCount?: number
  physicalDeviceCount?: number
  virtualLightGroupCount?: number
  [key: string]: any
}

export interface Space3dPackage {
  id: number
  packageKey: string
  version: string
  schemaVersion?: string
  kind?: string
  title: string
  units?: string
  coordinateSystem?: string
  scaleMode?: string
  scaleNote?: string
  minHaVersion?: string
  bundleSha256?: string
  bundleBytes?: number
  fileCount?: number
  status?: number
  revision?: number
  projectId?: number
  instanceId?: number
  importedAt?: string
  remark?: string
  stats?: Space3dStats
}

export interface Space3dBinding {
  deviceId?: number
  instanceId?: number
  entityId?: string
  domain?: string
  friendlyName?: string
  source?: string
  confidence?: number
  bindStatus?: number
  revision?: number
}

export interface Space3dTransform {
  anchor?: { x: number; y: number; z: number }
  /** 兼容旧扁平字段（后端补齐嵌套 anchor 后以 anchor 为准） */
  anchorX?: number
  anchorY?: number
  anchorZ?: number
  rotX?: number
  rotY?: number
  rotYDeg?: number
  rotZ?: number
  scaleX?: number
  scaleY?: number
  scaleZ?: number
  revision?: number
  source?: string
}

export interface Space3dObject {
  objectId: string
  deviceUid?: string
  name: string
  room?: string
  roomId?: string
  zoneId?: string
  zoneName?: string
  semanticClass?: string
  suggestedDomains?: string[]
  capabilities?: string[]
  assetRef: string | null
  anchor?: { x: number; y: number; z: number } | null
  bbox?: any
  rotYDeg?: number
  objectType?: 'physical' | 'virtual_light_group'
  capabilityMode?: 'model' | 'marker'
  markerKind?: 'virtual_light_group' | 'anchor'
  transform?: Space3dTransform
  binding?: Space3dBinding | null
}

export interface Space3dSceneAction {
  objectId: string
  service?: string
  params?: Record<string, any>
  [key: string]: any
}

export interface Space3dScene {
  sceneKey: string
  name?: string
  nativeTarget?: string
  actionCount?: number
  actions?: Space3dSceneAction[]
  binding?: { sceneId?: number; nativeEntityId?: string; revision?: number } | null
  unmapped?: { objectId: string; name?: string }[]
}

export interface Space3dShellInfo {
  source: 'shell_glb' | 'shell_walls' | 'zone_bounds' | 'none' | string
  label?: string
  mode?: string | null
  zoneWithBounds?: number
  wallCount?: number
  heightM?: number
  thicknessM?: number
  glb?: string | null
}

export interface Space3dHandoffAction {
  step?: number
  action: string
  tool?: string
  reason?: string
  next?: string
}

export interface Space3dHandoff {
  ready?: boolean
  shellSource?: string
  objects?: {
    total?: number
    physical?: number
    virtual?: number
    bound?: number
    boundPhysical?: number
    boundVirtual?: number
    unboundPhysical?: number
    unboundVirtual?: number
    [key: string]: any
  }
  scenes?: {
    total?: number
    bound?: number
    boundNative?: number
    boundLocal?: number
    unbound?: number
    totalActions?: number
    mappedActions?: number
    unmappedActions?: number
    [key: string]: any
  }
  transformOverrides?: number
  nextActions?: Space3dHandoffAction[]
  checklist?: string[]
  mcpTools?: string[]
  [key: string]: any
}

export interface Space3dPackageDetail extends Space3dPackage {
  manifest?: Record<string, any>
  objects: Space3dObject[]
  scenes: Space3dScene[]
  shell?: Space3dShellInfo
  handoff?: Space3dHandoff
}

export interface Space3dCandidate {
  deviceId?: number
  entityId?: string
  instanceId?: number
  friendlyName?: string
  domain?: string
  roomName?: string
  score?: number
  confidence?: number
  match?: string
  gaps?: string[]
}

export interface Space3dProposal {
  objectId: string
  name?: string
  room?: string
  suggestedDomains?: string[]
  candidates: Space3dCandidate[]
}

export interface Space3dProposeSkipped {
  objectId: string
  reason?: string
}

export interface Space3dActivateResult {
  channel?: 'native' | 'derived'
  totalActions?: number
  successActions?: number
  failedActions?: number
  unmapped?: { objectId: string; name?: string }[]
  results?: {
    objectId?: string
    entityId?: string
    domain?: string
    service?: string
    success: boolean
    error?: string
    httpStatus?: number
  }[]
}

// ============ 包列表 / 详情 / 导入 / 删除 ============

export const getSpace3dPackagePage = (params: {
  pageNo?: number
  pageSize?: number
  keyword?: string
  projectId?: number
}) => request.get({ url: '/saas/iot/space3d/package/page', params })

export const getSpace3dPackageDetail = (id: number) =>
  request.get({ url: '/saas/iot/space3d/package/get?id=' + id })

export const importSpace3dPackage = (data: FormData) =>
  request.upload({ url: '/saas/iot/space3d/package/import', data })

export const deleteSpace3dPackage = (id: number) =>
  request.delete({ url: '/saas/iot/space3d/package/delete?id=' + id })

/**
 * 导出整包 ZIP。
 *
 * 经 service 拦截器：blob 响应直接返回 response.data（Blob 本体），
 * 这里走 postOriginal 同款原始响应，避免被解包成 undefined。
 */
export const exportSpace3dPackage = (id: number) =>
  request.postOriginal({
    url: '/saas/iot/space3d/package/export?id=' + id,
    method: 'GET',
    responseType: 'blob'
  })

/**
 * 拉取包内资产（GLB / 贴图 / 预览图等）。
 *
 * 必须走 postOriginal 直通返回：service 拦截器对 arraybuffer 直接返回
 * response.data（ArrayBuffer），而 request.get 会再取 res.data → undefined，
 * 导致 GLTFLoader 解析到空内容。这里与导出接口同款直通，确保拿到真正的
 * ArrayBuffer（byteLength > 0）；若返回 Blob，stage 内再 arrayBuffer() 兜底。
 */
export const fetchSpace3dAssetBuffer = (packageId: number, path: string) =>
  request.postOriginal({
    url: '/saas/iot/space3d/package/asset',
    method: 'GET',
    params: { packageId, path },
    responseType: 'arraybuffer'
  })

// ============ 绑定 ============

export const proposeSpace3dBindings = (params: {
  packageId: number
  instanceId?: number
  minConfidence?: number
  objectIds?: string
}) => request.get({ url: '/saas/iot/space3d/binding/propose', params })

export const saveSpace3dBinding = (data: {
  packageId: number
  objectId: string
  deviceId?: number
  instanceId?: number
  entityId?: string
  source?: string
  force?: boolean
  expectedRevision?: number
  unbind?: boolean
}) => request.put({ url: '/saas/iot/space3d/object/binding', data })

// ============ 变换 ============

export const saveSpace3dTransform = (data: {
  packageId: number
  objectId: string
  anchor: { x: number; y: number; z: number }
  rotYDeg?: number
  rotX?: number
  rotZ?: number
  scaleX?: number
  scaleY?: number
  scaleZ?: number
  expectedRevision?: number
}) => request.put({ url: '/saas/iot/space3d/object/transform', data })

// ============ 场景 ============

export const getSpace3dSceneList = (packageId: number) =>
  request.get({ url: '/saas/iot/space3d/scene/list', params: { packageId } })

export const saveSpace3dSceneBinding = (data: {
  packageId: number
  sceneKey: string
  nativeEntityId?: string
  sceneId?: number
  expectedRevision?: number
}) => request.put({ url: '/saas/iot/space3d/scene/binding', data })

export const activateSpace3dScene = (data: {
  packageId: number
  sceneKey: string
  instanceId?: number
  dryRun?: boolean
}) => request.post({ url: '/saas/iot/space3d/scene/activate', data })
