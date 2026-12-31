/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'
import type { AnalysisMeta, AnalysisPointParams, LightingDefaults } from '@/views/saas/plan/designer/analysis/types'

/**
 * 方案设计器 API
 *
 * 单独一个文件而不是往 api/saas/plan/index.ts 里追加：
 * 那个文件是全方案模块共用的，设计器的接口又多又只被设计器用，
 * 混在一起后每次改设计器都要动共享文件（也更容易冲突）。
 */

/** 设计器数据：与后端 PlanDesignerRespVO 一一对应 */
export interface PlanDesignerVO {
  planId: string
  planNo?: string
  planName?: string
  projectName?: string
  customerName?: string
  status?: number
  /** 折扣率（0.85 = 8.5 折） */
  discount?: number
  /** 方案当前乐观锁版本号；快照保存作为 expectedRevision 提交，缺失按 0 处理 */
  revision?: number
  floorplans: DesignerFloorplan[]
  /** 墙段（全方案一次性返回，前端按 floorplanId 过滤，切楼层不再请求） */
  walls?: DesignerWall[]
  unplacedRooms: DesignerRoom[]
  unplacedItems: DesignerItem[]
  /** 方案级分析元数据（回路 / 尺寸标注，按楼层 id 分桶） */
  analysis?: AnalysisMeta | null
}

/**
 * 墙段
 *
 * 坐标是**原图像素**，与点位同一套坐标系 —— 光照遮挡和 WiFi 衰减都直接吃这份几何，
 * 换算成米只在需要时（比例尺已标定）做一次。
 */
export interface DesignerWall {
  id: any
  /** 前端生成的临时标识：新建未回填服务端 id 时用于快照回填 */
  clientId?: string
  planId?: any
  floorplanId: any
  x1: number
  y1: number
  x2: number
  y2: number
  /** 1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断 */
  wallType?: number
  /** 材质键：drywall/brick/concrete/rc/glass/low_e/wood_door/metal_door */
  material?: string
  thicknessPx?: number
  realThicknessM?: number
  /** 墙体颜色 #RRGGBB；空 = 按材质取建议色 */
  color?: string
  /** 不透明度 0~1 */
  opacity?: number
  /** 3D 矮墙高度（米） */
  heightM?: number
  openings?: DesignerOpening[]
}

/** 墙上的开口：门 / 窗 / 洞。门开合决定是否遮挡光与信号 */
export interface DesignerOpening {
  id: any
  /** 前端生成的临时标识：新建未回填服务端 id 时用于快照回填 */
  clientId?: string
  wallId?: any
  /** 本批新建墙的临时标识：服务端用 idMap 解析成真实 wallId */
  wallClientId?: any
  /** 1 门 / 2 窗 / 3 洞 */
  openingType?: number
  /** 沿墙段的位置 0~1（不用绝对坐标，墙加长后不会错位） */
  offsetRatio?: number
  widthPx?: number
  material?: string
  deviceId?: any
  /** 0 关 / 1 开 */
  manualState?: number
  heightM?: number
  /** 后端算好的当前开合（绑了门磁时以门磁为准） */
  open?: boolean
  /** 开合文案：「开（门磁）」「关（手动）」「关（门磁离线）」 */
  stateText?: string
}

export interface DesignerFloorplan {
  id: string
  name?: string
  imageUrl?: string
  imageWidth?: number
  imageHeight?: number
  /** 1 米 = 多少像素；空 = 未标定 */
  scaleRatio?: number
  floorIndex?: number
  sort?: number
  /*
   * 以下字段后端一直在下发，但这里长期没声明 —— 消费处只能 `as any`，改字段没有编译保护。
   * 补齐（依据后端 FloorplanVO 的实际响应，逐字段核对过）。
   */
  /** 层高（米），空按 2.8 兜底 */
  ceilingHeight?: number
  /** 已废弃：与 scaleRatio 语义重复，后端全为 null，前端无人读 */
  pixelsPerMeter?: number | null
  /** 设计器整份 JSON（分享接口下发的是裁剪版：只保留 version/height/phase/nodes/walls/openings/furniture/structs/beams/rooms/voids） */
  designerJson?: string | null
  /** 家具数组的 JSON 字符串（mm 坐标） */
  furnitureJson?: string | null
  /**
   * 后端算好的「这份方案是不是设计器导入的」。
   * 必须用 ?? 判断而不是 || —— 明确给了 false 时要相信 false，
   * 回退 designerJson 只是为了兼容还没带该字段的旧响应。
   */
  hasDesigner?: boolean
  /** 底图裁切（像素），空 = 前端自动检测内容边界 */
  cropX?: number | null
  cropY?: number | null
  cropW?: number | null
  cropH?: number | null
  /** 预渲染图（浅色/深色主题），当前全库为空 */
  renderImageLight?: string | null
  renderImageDark?: string | null
  rooms: DesignerRoom[]
  items: DesignerItem[]
}

export interface DesignerRoom {
  id: string
  /** 前端生成的临时标识：新建未回填服务端 id 时用于快照回填 */
  clientId?: string
  planId?: string
  floorplanId?: string | null
  name?: string
  sort?: number
  /** 1 矩形 / 2 多边形 */
  shapeType?: number
  rectX?: number
  rectY?: number
  rectW?: number
  rectH?: number
  polygon?: { x: number; y: number }[] | null
  areaSqm?: number | null
  /** 房间功能类型 key（照明标准表）；空串/空 = 未设置 */
  roomType?: string | null
  /** 本房间家具件数（服务端按几何归属算的只读字段；家具 JSON 没有 room_id） */
  furnitureCount?: number | null
}

/**
 * 设备可视化中间模型（后端 DeviceVisualVO 的镜像）
 *
 * 渲染层只认这一个模型，不认 HA 的原始状态字符串。
 * 2D 用 SVG/DOM 画，将来 3D 用 three.js 画，都消费它 —— 换渲染器不动数据层。
 */
/** 户型图风格变体 */
export interface FloorplanVariant {
  id: number
  floorplanId: number
  style: string
  name: string
  imageUrl: string
  imageWidth?: number
  imageHeight?: number
  source?: string
  active?: boolean
}

/** 生成风格变体；style 传 all 一次出全部内置风格 */
export const generateFloorplanVariants = async (floorplanId: number, style = 'all') => {
  return await request.post({
    url: '/saas/plan/designer/floorplan/variant/generate',
    params: { floorplanId, style }
  })
}

export const listFloorplanVariants = async (floorplanId: number) => {
  return await request.get({
    url: '/saas/plan/designer/floorplan/variant/list',
    params: { floorplanId }
  })
}

export const applyFloorplanVariant = async (floorplanId: number, variantId: number) => {
  return await request.put({
    url: '/saas/plan/designer/floorplan/variant/apply',
    params: { floorplanId, variantId }
  })
}

/** 保存点位外观（图标 / 尺寸）；不传的字段保持原值 */
// itemId 是雪花 ID，前端拿到的是字符串（超 JS 安全整数）。这里用 any 而不是 number，
// 免得调用方为了过类型把 id 转成数字——那会丢精度，后端报「明细不存在」。
export const saveItemStyle = async (itemId: any, iconKey?: string, pointSize?: number) => {
  const data: Record<string, any> = { itemId }
  if (iconKey !== undefined) data.iconKey = iconKey
  if (pointSize !== undefined) data.pointSize = pointSize
  return await request.put({ url: '/saas/plan/designer/item/style', data })
}

/** 点位绑定 / 解绑真实设备；deviceId 传 null 表示解绑 */
export const bindItemDevice = async (itemId: any, deviceId: number | null) => {
  return await request.put({ url: '/saas/plan/designer/item/bind-device', data: { itemId, deviceId } })
}

export interface DeviceVisual {
  deviceId?: number
  /** ha = 真实设备回读；local = 未绑实体时的本地状态（虚拟设备） */
  source?: 'ha' | 'local'
  /** light / switch / fan / cover / climate / sensor / media_player / lock */
  domain?: string
  available?: boolean
  unavailableReason?: string
  /** 归一化开关：灯/开关/风扇 on，窗帘 open，空调非 off */
  on?: boolean
  /** 0~100（HA 的 0~255 已在后端换算） */
  brightnessPct?: number
  /** 开尔文 */
  colorTempK?: number
  /** #rrggbb */
  rgbHex?: string
  /** 0~100 */
  positionPct?: number
  fanSpeed?: string
  hvacMode?: string
  targetTemp?: number
  currentTemp?: number
  numericValue?: number
  unit?: string
  stateText?: string
  rawState?: string
}

export interface DesignerItem {
  id: string
  planId?: string
  roomId?: string | null
  productId?: string
  productName?: string
  productModel?: string
  unit?: string
  quantity?: number
  originPrice?: number
  finalPrice?: number
  amount?: number
  isGift?: boolean
  remark?: string
  /** 1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他 */
  /** 绑定的真实设备；为空 = 纯展示点位 */
  deviceId?: number
  /** 显示尺寸 px；为空用默认 22 */
  pointSize?: number
  /** 设备状态中间模型；deviceId 为空时为 undefined */
  deviceVisual?: DeviceVisual
  /** 设备品类（只读展示用，后端聚合返回） */
  deviceDomain?: any
  pointType?: number
  /** 为空 = 还没放到图上 */
  posX?: number | null
  posY?: number | null
  rotation?: number
  iconKey?: string
  /** 来自公开分享数据、可直接 <img src> 的图标地址（图片 URL 或 base64 SVG）；空则按 iconKey 走离线图标集 */
  iconUrl?: string
  /** 点位级专业参数覆盖（照度 / WiFi）；null = 无覆盖 */
  params?: AnalysisPointParams | null
  /** 产品库提供的照明默认参数（只读展示用）；null = 产品未填 */
  lightingDefaults?: LightingDefaults | null
}

/** 设计器聚合数据：方案头 + 每张户型图（含房间轮廓、点位）+ 未放置的房间/点位 */
export const getDesignerData = async (planId: string) => {
  return await request.get<PlanDesignerVO>({ url: '/saas/plan/designer/get', params: { planId } })
}

/** 新增/修改户型图：id 为空即新增 */
export const saveFloorplan = async (data: any) => {
  return await request.post<number>({ url: '/saas/plan/designer/floorplan/save', data })
}

/**
 * 只保存装修效果图（不动底图、房间、点位）
 *
 * 单独一个接口是为了「先布点、后生成图」这个真实顺序：生成图需要拿底图去做，
 * 所以效果图往往在户型图建好之后才有，得能补传。
 * 传 null / 空串 = 清空，册子退回按房间矩形现画的平面图。
 */
export const saveFloorplanRenderImages = async (data: {
  id: number | string
  renderImageLight?: string | null
  renderImageDark?: string | null
}) => {
  return await request.put({ url: '/saas/plan/designer/floorplan/render-images', data })
}

/** 删除户型图：图上有房间时后端会拒绝，并把房间数放进错误信息 */
export const deleteFloorplan = async (id: number | string) => {
  return await request.delete({ url: '/saas/plan/designer/floorplan/delete?id=' + id })
}

/** 保存房间轮廓：id 为空即在画布上新建房间 */
export const saveRoomShape = async (data: any) => {
  return await request.put<number>({ url: '/saas/plan/designer/room/shape', data })
}

/** 删除房间：房间内还有点位时后端会拒绝 */
export const deleteRoom = async (id: number | string) => {
  return await request.delete({ url: '/saas/plan/designer/room/delete?id=' + id })
}

/** 单个点位拖拽结束后立即保存（不整页保存） */
export const saveItemPosition = async (data: { itemId: any; x: number; y: number; rotation?: number }) => {
  return await request.put({ url: '/saas/plan/designer/item/position', data })
}

/** 批量保存点位坐标（整页保存） */
export const batchSavePositions = async (data: any[]) => {
  return await request.put({ url: '/saas/plan/designer/item/positions', data })
}

// ==================== 整层快照保存（乐观锁 + 幂等） ====================

/** 快照保存请求体：整份几何全量提交，expectedRevision 做乐观锁校验 */
export interface PlanSnapshotPayload {
  planId: any
  expectedRevision: number
  floorplans: any[]
  rooms: any[]
  walls: any[]
  openings: any[]
  items: any[]
  deleted: { roomIds: any[]; wallIds: any[]; openingIds: any[] }
  /** 方案级分析元数据（回路 / 尺寸标注）；至少 {} */
  analysis?: AnalysisMeta
}

/** 快照保存响应：新版本号 + clientId → 服务端 id 回填表 */
export interface PlanSnapshotResp {
  revision: number
  idMap: Record<string, any>
  savedAt?: string
}

/**
 * 整层快照保存
 *
 * requestId 作为幂等键通过 X-Request-Id 头发送：同一份内容重试复用同一个编号，
 * 内容变化后换新编号；服务端对同 key 同 body 直接回放，不同 body 返回 409。
 */
export const saveDesignerSnapshot = async (
  data: PlanSnapshotPayload,
  requestId: string
): Promise<PlanSnapshotResp> => {
  return await request.put({
    url: '/saas/plan/designer/snapshot',
    data,
    headers: { 'X-Request-Id': requestId }
  })
}

/** 从产品面板拖到画布：创建明细 + 写坐标 */
export const addDesignerPoint = async (data: any) => {
  return await request.post<number>({ url: '/saas/plan/designer/item/add', data })
}

/**
 * 导出方案专业分析报告 PDF（blob 下载）
 *
 * 请求体携带当前层已运行的照度 / WiFi / 回路结果，未运行的段传 null；
 * 后端生成中文 PDF 并以字节流返回，前端落盘为本地文件。
 */
export const exportAnalysisReport = async (data: any) => {
  // 注意：blob 响应经 service 拦截器直接返回 response.data（Blob 本体），
  // 必须用 postOriginal 取返回值；用 post 会被解包成 res.data = undefined。
  return await request.postOriginal<Blob>({
    url: '/saas/plan/analysis/pdf',
    data,
    responseType: 'blob'
  })
}

/** 删除点位 */
export const deleteDesignerItem = async (id: number | string) => {
  return await request.delete({ url: '/saas/plan/designer/item/delete?id=' + id })
}

/**
 * 控制点位设备（统一入口）
 *
 * HA 是可选能力：绑了实体 → 后端转发真实下发；没绑 → 后端写本地状态（虚拟设备）。
 * 前端不需要判断客户有没有装 HA，两条路走同一个接口。
 * 返回 { success, message, visual }：失败原因要弹给用户（令牌过期/设备离线），不能吞。
 */
export const controlPlanItem = async (data: {
  itemId: any
  service: string
  data?: Record<string, any>
}) => {
  return await request.put({
    url: '/saas/plan/designer/item/control',
    data
  })
}

// ==================== 墙体 / 门窗 / 比例尺 ====================

/** 新增或修改墙段：id 为空即新增。两点重合会被后端拒绝（零长度墙没法算遮挡） */
export const saveWall = async (data: {
  id?: any
  planId: any
  floorplanId: any
  x1: number
  y1: number
  x2: number
  y2: number
  wallType?: number
  material?: string
  thicknessPx?: number
  realThicknessM?: number | null
  color?: string
  opacity?: number
  heightM?: number
}) => {
  return await request.post<number>({ url: '/saas/plan/designer/wall/save', data })
}

/** 删除墙段：连带删掉它上面的门窗开口 */
export const deleteWall = async (id: number | string) => {
  return await request.delete({ url: '/saas/plan/designer/wall/delete?id=' + id })
}

/** 新增或修改门窗开口：offsetRatio 是沿墙段的位置 0~1 */
export const saveOpening = async (data: {
  id?: any
  planId: any
  wallId: any
  openingType?: number
  offsetRatio?: number
  widthPx?: number
  material?: string
  deviceId?: any
  manualState?: number
  heightM?: number
}) => {
  return await request.post<number>({ url: '/saas/plan/designer/opening/save', data })
}

/** 删除门窗开口 */
export const deleteOpening = async (id: number | string) => {
  return await request.delete({ url: '/saas/plan/designer/opening/delete?id=' + id })
}

/** 场景里的一条动作（后端已按「房间名 + 设备域」落到具体点位上） */
export interface PlanSceneAction {
  itemId: number | string
  entityId: string
  domain: string
  service: string
  /** 相对场景开始的延迟毫秒 —— 动线靠它 */
  delayMs: number
  data: Record<string, any>
}

/** 方案可播放的场景（场景模板库 × 当前方案 现场解析） */
export interface PlanScene {
  id: number
  code: string
  name: string
  category: string
  iconKey?: string
  description?: string
  /** 能落到本方案点位上的动作数 */
  matchedActions: number
  /** 模板声明的动作总数；与 matchedActions 不等说明方案缺某些房间的设备 */
  totalActions: number
  actions: PlanSceneAction[]
}

/**
 * 取本方案能播的场景
 *
 * 用模板库现场解析，不依赖预先实例化 —— 同一套模板能应用到任何方案。
 * 只返回「至少有一条动作能落到本方案点位」的场景。
 */
export const getPlanScenes = async (planId: number | string) => {
  return await request.get<PlanScene[]>({ url: '/saas/plan/designer/scenes', params: { planId } })
}

/** 导入结果：外部设计器方案落库统计 */
export interface PlanDesignerImportRespVO {
  floorplanId?: number | string
  roomsCreated: number
  itemsCreated: number
  itemsSkipped: number
  warnings: string[]
}

/**
 * 导入外部户型设计器（house-plan-designer）导出的方案 JSON。
 *
 * 用途：客户/设计师在独立设计器里排好户型与点位后，导出 .json 交回平台，
 * 由后端解析并写入本方案的 plan_room / plan_item，使数据进入我方数据库、
 * 能与产品库、报价、设备等其他数据关联。公开的设计器页本身不存业务数据。
 */
export const importDesignerJson = async (data: {
  planId: number | string
  floorplanId?: number | string | null
  fileJson: string
  scaleRatio?: number
  ceilingHeight?: number
}) => {
  return await request.post<PlanDesignerImportRespVO>({
    url: '/saas/plan/designer/import-designer-json',
    data
  })
}
