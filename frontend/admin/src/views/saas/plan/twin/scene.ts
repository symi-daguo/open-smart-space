/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * TwinScene — 3D 数字孪生运行时
 *
 * 技术要点（详见 docs/3d-digital-twin.md）：
 *  - 渲染：Three.js r187 WebGLRenderer，ACES 色调映射 + RoomEnvironment PMREM 环境光 + PCF 软阴影；
 *    关闭 alpha:false 并用 CSS 渐变做浅色建筑沙盘底，和 ha-digital-twin 的浅色全屏剖切保持一致。
 *  - 相机：正交剖切视角（拖动环绕 / 滚轮缩放 / 右键平移 / 双击复位）+ 第一人称漫游（WASD + 拖动环视 +
 *    2D 墙体/家具碰撞），漫游时自动恢复完整墙高。
 *  - 交互：隐形拾取球 Raycaster 命中点位；悬停/选中/子系统过滤降低未选中设备存在感；
 *    每个点位按 DeviceVisual 驱动灯光光晕 / 色温彩光 / 窗帘开合 / 空调气流 / 摄像头视锥 / 告警脉冲。
 *  - 性能：静态几何合并、阴影贴图只在需要时重绘、无动画时按需渲染（不空转 rAF）、
 *    质量档限制 DPR，dispose 时释放全部几何/材质/贴图/环境贴图/渲染器。
 *  - 模型：既支持根据方案数据程序化生成的户型，也支持导入 GLB + TwinManifest（节点名匹配绑定）。
 */
import { THREE, GLTFLoader, RoomEnvironment, loadThreeKit } from './three'
import { buildTwinMaterials } from './materials'
import { buildPlanScene, makeRoomLabel } from './geometry'
import { createMarkerRig } from './rig'
import { exportGlbScene } from './exporter'
import type { TwinDiagnostic, TwinManifest } from './types'
import type { BoundsInfo, CollisionSeg, MarkerRig, PlanSceneData, RoomInfo, TwinMaterialLib, TwinPathRig } from './internal'

export interface TwinPlanInput {
  floorplan: any
  rooms: any[]
  items: any[]
  walls: any[]
  itemRoom: Map<string, string>
}

export interface TwinSceneCallbacks {
  onPick: (nodeId: string | null) => void
  onHover: (hover: { nodeId: string; x: number; y: number } | null) => void
  onFallback: (reason: string) => void
}

export interface TwinSceneOptions {
  host: HTMLElement
  manifest: TwinManifest
  plan: TwinPlanInput | null
  systems: Record<string, string>
  quality: 'low' | 'medium' | 'high'
  reducedMotion: boolean
  callbacks: TwinSceneCallbacks
  /** 场景风格：不传则按房间/点位自动识别 */
  style?: 'home' | 'office'
  /** 已加载的办公家具套件（办公风可选） */
  officeKit?: any
  /** 设备造型偏好（itemId / adapter → 造型 id） */
  deviceModels?: Record<string, string>
}

interface MarkerRuntime {
  visual: any | null
  available: boolean
  dimmed: boolean
  on: boolean
  alert: boolean
  alertRaw: boolean
  airflowOn: boolean
  airflowSpeed: number
  coneVisible: boolean
  brightness: number
  position: number
  // 当前动画值
  halo: number
  haloTarget: number
  haloScale: number
  haloScaleTarget: number
  emissive: number
  emissiveTarget: number
  color: any
  colorTarget: any
  curtain: number
  curtainTarget: number
  airflow: number
  airflowTarget: number
  airflowColor: any
  airflowColorTarget: any
}

interface CamView {
  target: any
  theta: number
  phi: number
  zoom: number
}

const clamp = (v: number, lo: number, hi: number) => Math.max(lo, Math.min(hi, v))
const HEX_RE = /^#[0-9a-fA-F]{6}$/
const easeOut = (t: number) => 1 - Math.pow(1 - t, 3)

const kelvinToColor = (kelvin: number, THREE_NS: any): any => {
  const t = clamp(Number(kelvin) || 4000, 1800, 9000) / 100
  let r: number
  let g: number
  let b: number
  if (t <= 66) {
    r = 255
    g = 99.4708025861 * Math.log(t) - 161.1195681661
  } else {
    r = 329.698727446 * Math.pow(t - 60, -0.1332047592)
    g = 288.1221695283 * Math.pow(t - 60, -0.0755148492)
  }
  if (t >= 66) b = 255
  else if (t <= 19) b = 0
  else b = 138.5177312231 * Math.log(t - 10) - 305.0447927307
  return new THREE_NS.Color(clamp(r, 0, 255) / 255, clamp(g, 0, 255) / 255, clamp(b, 0, 255) / 255)
}

export class TwinScene {
  private opts: TwinSceneOptions
  private host: HTMLElement
  private callbacks: TwinSceneCallbacks
  private disposed = false
  private ready = false
  private reducedMotion = false
  private quality: 'low' | 'medium' | 'high'

  private renderer: any = null
  private canvas: any = null
  private scene: any = null
  private cameraOrbit: any = null
  private cameraWalk: any = null
  private pmrem: any = null
  private envRT: any = null
  private dirLight: any = null
  private fillLight: any = null
  private pointLight: any = null
  private lib: TwinMaterialLib | null = null
  private libMaterials: Set<any> = new Set()

  private manifest: TwinManifest
  private autoManifest: TwinManifest
  private plan: TwinPlanInput | null
  private systems: Record<string, string>
  private runtime = new Map<string, MarkerRuntime>()
  private markers = new Map<string, MarkerRig>()
  private pickables: any[] = []
  private rooms: RoomInfo[] = []
  private collision: CollisionSeg[] = []
  private bounds: BoundsInfo = { minX: -4, maxX: 4, minZ: -3, maxZ: 3, width: 8, depth: 6, height: 2.8 }
  private wallHeight = 2.8
  private cutHeight = 1.22
  private paths: TwinPathRig[] = []
  private data: PlanSceneData | null = null
  private contentRoot: any = null
  private labelsGroup: any = null
  private extraDispose: Array<() => void> = []
  private mode: 'procedural' | 'glb' = 'procedural'
  private items: any[] = []
  private nodeRoom = new Map<string, string>()
  private adapterByNode = new Map<string, string>()
  private entityByNode = new Map<string, string>()
  private itemByNode = new Map<string, string>()

  // 相机（正交轨道）
  private target: any = null
  private theta = 0
  private phi = 0.86
  private zoom = 1
  private baseViewHeight = 10
  private aspect = 16 / 9
  private viewportW = 1
  private viewportH = 1
  private prevView: CamView | null = null
  private tween: any = null
  private cutaway = true
  private cutawaySupported = true
  private selectedNodeId: string | null = null
  private filterAllowed: Set<string> | null = null
  private showCameraCones = false
  private transitioning = false
  private lastFrameStats = { calls: 0, triangles: 0 }
  // 场景风格 / 办公套件
  private forcedStyle: 'home' | 'office' | undefined = undefined
  private officeKit: any = null
  private deviceModels: Record<string, string> = {}
  // 顶部机电动效（气流 / 灯带）
  private ceilingHvacTarget = 0
  private ceilingHvacMix = 0
  private ceilingLightTarget = 0.7
  private ceilingLightMix = 0.7

  // 漫游
  private walkActive = false
  private walkX = 0
  private walkZ = 0
  private walkYaw = 0
  private walkPitch = 0
  private walkPrevView: CamView | null = null
  private walkWasCutaway = true
  private walkInput = { forward: false, back: false, left: false, right: false }
  private keys = new Set<string>()

  // 交互
  private pointers = new Map<number, { x: number; y: number }>()
  private dragMode: 'rotate' | 'pan' | 'look' | null = null
  private dragStart = { x: 0, y: 0, t: 0 }
  private dragLast = { x: 0, y: 0 }
  private dragMoved = 0
  private pinchLast = 0
  private lastHoverCheck = 0
  private lastHoverId: string | null = null
  private raycaster: any = null

  // 渲染循环
  private rafId = 0
  private lastT = 0
  private needsRender = true
  private resizeObs: ResizeObserver | null = null
  private boundHandlers: Array<[EventTarget, string, any, any?]> = []

  constructor(opts: TwinSceneOptions) {
    this.opts = opts
    this.host = opts.host
    this.callbacks = opts.callbacks
    this.manifest = opts.manifest
    this.autoManifest = opts.manifest
    this.plan = opts.plan
    this.systems = opts.systems || {}
    this.quality = opts.quality || 'high'
    this.reducedMotion = !!opts.reducedMotion
    this.forcedStyle = opts.style
    this.officeKit = opts.officeKit || null
    this.deviceModels = opts.deviceModels || {}
  }

  // ==================== 初始化 ====================

  async init(): Promise<void> {
    await loadThreeKit()
    if (this.disposed) return
    this.lib = buildTwinMaterials()
    for (const m of this.lib.materials) this.libMaterials.add(m)
    this.raycaster = new THREE.Raycaster()
    this.initRenderer()
    this.initScene()
    this.rebuildPlan(this.manifest, this.plan, this.systems)
    this.applyStates(this.plan?.items || [])
    this.bindEvents()
    this.resize()
    this.ready = true
    this.requestRender()
  }

  private dprForQuality(): number {
    const raw = typeof window !== 'undefined' ? window.devicePixelRatio || 1 : 1
    if (this.quality === 'low') return Math.min(raw, 1.15)
    if (this.quality === 'medium') return Math.min(raw, 1.5)
    return Math.min(raw, 2)
  }

  private initRenderer() {
    this.renderer = new THREE.WebGLRenderer({
      antialias: this.quality !== 'low',
      alpha: true,
      powerPreference: 'high-performance',
      preserveDrawingBuffer: false
    })
    this.renderer.outputColorSpace = THREE.SRGBColorSpace
    this.renderer.toneMapping = THREE.ACESFilmicToneMapping
    this.renderer.toneMappingExposure = 1.02
    this.renderer.shadowMap.enabled = this.quality !== 'low'
    this.renderer.info.autoReset = false
    this.renderer.shadowMap.type = THREE.PCFSoftShadowMap
    this.renderer.shadowMap.autoUpdate = false
    this.renderer.setPixelRatio(this.dprForQuality())
    this.canvas = this.renderer.domElement
    this.canvas.style.display = 'block'
    this.canvas.style.width = '100%'
    this.canvas.style.height = '100%'
    this.canvas.style.touchAction = 'none'
    this.canvas.style.outline = 'none'
    this.canvas.setAttribute('tabindex', '0')
    this.canvas.setAttribute('role', 'application')
    this.canvas.setAttribute('aria-label', '3D 户型数字孪生画布')
    this.host.appendChild(this.canvas)
  }

  private initScene() {
    this.scene = new THREE.Scene()
    this.scene.background = null

    this.cameraOrbit = new THREE.OrthographicCamera(-5, 5, 5, -5, 0.1, 300)
    this.cameraWalk = new THREE.PerspectiveCamera(66, 16 / 9, 0.05, 160)
    this.cameraWalk.rotation.order = 'YXZ'
    this.target = new THREE.Vector3(0, 0.35, 0)

    // 室内环境反射（程序化 RoomEnvironment，无需外部 HDR 文件）
    try {
      this.pmrem = new THREE.PMREMGenerator(this.renderer)
      const envScene = new RoomEnvironment()
      this.envRT = this.pmrem.fromScene(envScene, 0.04)
      this.scene.environment = this.envRT ? this.envRT.texture : null
      if ('environmentIntensity' in this.scene) this.scene.environmentIntensity = 0.55
      const disposeEnv = (envScene as any)?.dispose
      if (typeof disposeEnv === 'function') disposeEnv.call(envScene)
    } catch {
      this.scene.environment = null
    }

    const hemi = new THREE.HemisphereLight(0xffffff, 0xd5dde8, 0.5)
    this.scene.add(hemi)

    this.dirLight = new THREE.DirectionalLight(0xfff6e8, 1.5)
    this.dirLight.castShadow = this.quality !== 'low'
    const shadowSize = this.quality === 'low' ? 512 : this.quality === 'medium' ? 1024 : 2048
    this.dirLight.shadow.mapSize.set(shadowSize, shadowSize)
    this.dirLight.shadow.bias = -0.0005
    this.dirLight.shadow.normalBias = 0.025
    this.scene.add(this.dirLight)
    this.scene.add(this.dirLight.target)

    this.fillLight = new THREE.DirectionalLight(0xbfd8ff, 0.35)
    this.scene.add(this.fillLight)

    this.pointLight = new THREE.PointLight(0xffe2b0, 0, 6, 2)
    this.pointLight.visible = false
    this.scene.add(this.pointLight)
  }

  // ==================== 内容构建 ====================

  private disposeContent() {
    if (this.pmrem) {
      // 保持 envRT（不随内容重建）
    }
    if (this.contentRoot) {
      this.scene?.remove(this.contentRoot)
      const seen = new Set<any>()
      this.contentRoot.traverse((obj: any) => {
        if (obj.geometry) {
          obj.geometry.dispose?.()
        }
        const mats = Array.isArray(obj.material) ? obj.material : obj.material ? [obj.material] : []
        for (const m of mats) {
          if (this.libMaterials.has(m) || seen.has(m)) continue
          seen.add(m)
          if (m.map && m.map.dispose) m.map.dispose?.()
          m.dispose?.()
        }
      })
      this.contentRoot = null
    }
    for (const fn of this.extraDispose) {
      try {
        fn()
      } catch {
        /* ignore */
      }
    }
    this.extraDispose = []
    this.data = null
    this.markers.clear()
    this.runtime.clear()
    this.pickables = []
    this.rooms = []
    this.collision = []
    this.paths = []
    this.labelsGroup = null
    this.nodeRoom.clear()
    this.adapterByNode.clear()
    this.entityByNode.clear()
    this.itemByNode.clear()
    this.selectedNodeId = null
    this.prevView = null
    this.tween = null
    this.walkActive = false
    this.transitioning = false
    if (this.pointLight) {
      this.pointLight.intensity = 0
      this.pointLight.visible = false
    }
  }

  private indexManifest() {
    for (const n of this.manifest.nodes || []) {
      if (n.room_id) this.nodeRoom.set(n.id, n.room_id)
    }
    for (const b of this.manifest.bindings || []) {
      this.adapterByNode.set(b.node_id, b.adapter)
      this.entityByNode.set(b.node_id, b.entity_id)
      if (b.options?.item_id != null) this.itemByNode.set(b.node_id, String(b.options.item_id))
    }
  }

  /** 重新按方案数据构建程序化户型（楼层切换 / 方案保存后调用，复用 WebGL 上下文） */
  rebuildPlan(manifest: TwinManifest, plan: TwinPlanInput | null, systems: Record<string, string>) {
    if (!this.ready && !this.scene) return
    this.disposeContent()
    this.manifest = manifest
    this.autoManifest = manifest
    this.plan = plan
    this.systems = systems || {}
    this.mode = 'procedural'
    this.cutawaySupported = true
    this.indexManifest()
    if (!plan) {
      this.requestRender()
      return
    }
    const data = buildPlanScene({
      manifest,
      floorplan: plan.floorplan,
      rooms: plan.rooms,
      items: plan.items,
      walls: plan.walls,
      itemRoom: plan.itemRoom,
      systems: this.systems,
      lib: this.lib!,
      style: this.forcedStyle,
      officeKit: this.officeKit,
      deviceModels: this.deviceModels
    })
    this.data = data
    this.contentRoot = data.root
    this.scene.add(data.root)
    // 环境灯光跟随场景范围
    this.updateLightsForBounds(data.bounds)
    this.syncFromData(data)
    this.wallsGroup = data.wallsGroup
    this.applyCutaway(this.cutaway)
    this.cameraToOverview(true)
    this.applyStates(plan.items)
    this.markShadowDirty()
    this.requestRender()
  }

  private wallsGroup: any = null

  private syncFromData(data: PlanSceneData) {
    this.markers = data.markers
    this.pickables = data.pickables
    this.rooms = data.rooms
    this.collision = data.collision
    this.bounds = data.bounds
    this.wallHeight = data.wallHeight
    this.cutHeight = data.cutHeight
    this.paths = data.paths
    this.labelsGroup = data.labelsGroup
    this.extraDispose.push(...data.extraDispose)
    for (const [id, rig] of data.markers) {
      this.runtime.set(id, this.makeRuntime())
    }
  }

  private updateLightsForBounds(b: BoundsInfo) {
    const cx = (b.minX + b.maxX) / 2
    const cz = (b.minZ + b.maxZ) / 2
    const span = Math.max(b.width, b.depth, 4)
    if (this.dirLight) {
      this.dirLight.position.set(cx - span * 0.55, span * 1.25 + 4, cz + span * 0.65)
      this.dirLight.target.position.set(cx, 0, cz)
      const cam = this.dirLight.shadow.camera
      const r = span * 0.78 + 2.4
      cam.left = -r
      cam.right = r
      cam.top = r
      cam.bottom = -r
      cam.near = 0.5
      cam.far = span * 4 + 20
      cam.updateProjectionMatrix()
    }
    if (this.fillLight) {
      this.fillLight.position.set(cx + span * 0.6, span * 0.7, cz - span * 0.6)
    }
  }

  private markShadowDirty() {
    if (this.renderer?.shadowMap) this.renderer.shadowMap.needsUpdate = true
  }

  private makeRuntime(): MarkerRuntime {
    return {
      visual: null,
      available: true,
      dimmed: false,
      on: false,
      alert: false,
      alertRaw: false,
      airflowOn: false,
      airflowSpeed: 0.8,
      coneVisible: false,
      brightness: 1,
      position: 100,
      halo: 0,
      haloTarget: 0,
      haloScale: 1,
      haloScaleTarget: 1,
      emissive: 0.08,
      emissiveTarget: 0.08,
      color: new THREE.Color(0xffd9a0),
      colorTarget: new THREE.Color(0xffd9a0),
      curtain: 0.16,
      curtainTarget: 0.16,
      airflow: 0,
      airflowTarget: 0,
      airflowColor: new THREE.Color(0x8fd3ff),
      airflowColorTarget: new THREE.Color(0x8fd3ff)
    }
  }

  // ==================== 状态驱动 ====================

  applyStates(items: any[]) {
    this.items = items || []
    if (!this.markers.size) {
      this.ceilingLightTarget = 0.7
      this.ceilingHvacTarget = 0
      this.refreshDynamicLight()
      this.requestRender()
      return
    }
    const byId = new Map<string, any>()
    for (const it of this.items) byId.set(String(it.id), it)
    for (const [nodeId, rig] of this.markers) {
      const itemId = rig.itemId
      const item = itemId ? byId.get(itemId) : null
      const visual = item?.deviceVisual || null
      const rt = this.runtime.get(nodeId)
      if (!rt) continue
      rt.visual = visual
      if (!visual) {
        rt.available = true
        rt.on = false
        rt.alert = false
        rt.alertRaw = false
        rt.airflowOn = false
        rt.brightness = 0
        rt.position = 100
      } else {
        const domain = String(visual.domain || rig.adapter || '').toLowerCase()
        rt.available = visual.available !== false
        const mode = String(visual.hvacMode || '').toLowerCase()
        if (domain === 'cover') {
          rt.on = visual.available !== false
          rt.position = clamp(Number(visual.positionPct) >= 0 ? Number(visual.positionPct) : 50, 0, 100)
        } else if (domain === 'climate') {
          rt.on = rt.available && visual.on !== false && (!mode || mode !== 'off')
          rt.airflowSpeed = { low: 0.5, medium: 0.8, high: 1.15, auto: 0.9 }[String(visual.fanSpeed || 'auto')] || 0.8
          rt.airflowOn = rt.on
        } else {
          rt.on = visual.on === true || visual.on === 1 || visual.on === 'on'
          rt.alertRaw = domain === 'binary_sensor' && rt.on
        }
        const bright = Number(visual.brightnessPct)
        rt.brightness = Number.isFinite(bright)
          ? clamp(bright / 100, 0.04, 1)
          : rt.on
            ? 1
            : 0.04

        // 灯光颜色（rgbHex 优先，其次色温）
        if (rig.adapter === 'light') {
          const rgb = visual.rgbHex
          if (typeof rgb === 'string' && HEX_RE.test(rgb)) {
            rt.colorTarget.set(rgb)
          } else if (Number.isFinite(Number(visual.colorTempK))) {
            rt.colorTarget.copy(kelvinToColor(Number(visual.colorTempK), THREE))
          } else {
            rt.colorTarget.set(0xffd9a0)
          }
        }
        if (rig.adapter === 'climate') {
          rt.airflowColorTarget.set(mode === 'heat' ? 0xffb27a : mode === 'dry' ? 0xffe0a0 : 0x8fd3ff)
        }
      }
      this.syncMarkerTargets(rig, rt)
    }
    // 顶部机电统计：灯带亮度跟随已开灯具比例，气流跟随空调/新风开启
    let lightSum = 0
    let lightCount = 0
    let hvacOn = 0
    for (const [nid, rig] of this.markers) {
      const rt = this.runtime.get(nid)
      if (!rt) continue
      if (rig.adapter === 'light') {
        lightCount++
        if (rt.on && rt.available && !rt.dimmed) lightSum += rt.brightness
      } else if (rig.adapter === 'climate' || rig.adapter === 'fan') {
        if (rt.on && rt.available && !rt.dimmed) hvacOn++
      }
    }
    this.ceilingLightTarget = lightCount ? 0.28 + 0.72 * clamp(lightSum / lightCount, 0, 1) : 0.7
    this.ceilingHvacTarget = hvacOn > 0 ? 1 : 0
    // 环境灯 / 颜色
    this.refreshDynamicLight()
    this.refreshTints()
    this.transitioning = true
    this.requestRender()
  }

  private syncMarkerTargets(rig: MarkerRig, rt: MarkerRuntime) {
    const show = rt.available && !rt.dimmed
    if (rig.core) {
      rig.core.visible = !rt.dimmed
      rig.core.scale?.setScalar(rt.available ? 1 : 0.84)
    }
    let halo = 0
    let haloScale = 1
    let emissive = 0.08
    let curtain = 0.16
    let airflow = 0
    let coneVisible = false

    if (rig.adapter === 'light') {
      const b = clamp(rt.brightness, 0.04, 1)
      if (show && rt.on) {
        halo = 0.24 + 0.3 * b
        haloScale = 0.74 + 0.34 * b
        emissive = 0.35 + 1.15 * b
      }
    } else if (rig.adapter === 'cover') {
      curtain = 0.16 + 0.84 * (1 - clamp(rt.position, 0, 100) / 100)
    } else if (rig.adapter === 'climate') {
      if (show && rt.airflowOn) {
        airflow = 1
        if (rig.airflow) rig.airflow.group.visible = true
      }
    } else if (rig.adapter === 'camera') {
      coneVisible = show && (this.selectedNodeId === rig.nodeId || this.showCameraCones)
    } else if (rig.adapter === 'binary_sensor') {
      rt.alert = show && rt.alertRaw
    }
    if (rig.adapter !== 'light' && rig.glowMat && show && rt.on) {
      emissive = rig.adapter === 'climate' ? 1.1 : 1.35
    }
    rt.haloTarget = halo
    rt.haloScaleTarget = haloScale
    rt.emissiveTarget = emissive
    rt.curtainTarget = curtain
    rt.airflowTarget = airflow
    rt.coneVisible = coneVisible
    if (rig.cone) rig.cone.visible = coneVisible
    if (rig.airflow) rig.airflow.group.visible = airflow > 0.02 || rt.airflow > 0.02
  }

  private refreshDynamicLight() {
    if (!this.pointLight) return
    if (!this.markers.size || this.quality === 'low') {
      this.pointLight.intensity = 0
      this.pointLight.visible = false
      return
    }
    let bestRig: MarkerRig | null = null
    let bestRt: MarkerRuntime | null = null
    for (const [id, rig] of this.markers) {
      if (rig.adapter !== 'light') continue
      const rt = this.runtime.get(id)
      if (!rt || !rt.available || rt.dimmed || !rt.on) continue
      if (!bestRt || rt.brightness > bestRt.brightness) {
        bestRt = rt
        bestRig = rig
      }
    }
    if (!bestRig || !bestRt) {
      this.pointLight.intensity = 0
      this.pointLight.visible = false
      return
    }
    this.pointLight.visible = true
    this.pointLight.position.set(bestRig.center.x, bestRig.center.y + 0.35, bestRig.center.z)
    this.pointLight.color.copy(bestRt.colorTarget)
    this.pointLight.intensity = 1.6 + 5.2 * bestRt.brightness
    this.pointLight.distance = 6
  }

  private refreshTints() {
    const selectedRoom = this.selectedNodeId ? this.nodeRoom.get(this.selectedNodeId) : null
    for (const room of this.rooms) {
      const tint = room.tint
      if (!tint) continue
      const base = Number(tint.userData?.baseOpacity) || 0.22
      let opacity = base
      if (this.filterAllowed) {
        const hasMatch = [...this.markers.values()].some(
          (rig) => rig.system && this.filterAllowed!.has(rig.system) && this.nodeRoom.get(rig.nodeId) === room.roomId
        )
        opacity = hasMatch ? base + 0.12 : Math.max(0.04, base * 0.45)
      } else if (selectedRoom && selectedRoom === room.roomId) {
        opacity = base + 0.14
      }
      tint.material.opacity = opacity
    }
  }

  // ==================== 选择 / 过滤 / 剖切 ====================

  setSelected(nodeId: string | null, focus = true) {
    if (this.selectedNodeId === nodeId) {
      if (nodeId && focus) this.focusNode(nodeId)
      return
    }
    const hadSelection = !!this.selectedNodeId
    if (this.selectedNodeId) {
      const prevRig = this.markers.get(this.selectedNodeId)
      if (prevRig?.focusRing) prevRig.focusRing.visible = false
      if (prevRig?.cone) {
        const prevRt = this.runtime.get(this.selectedNodeId)
        if (prevRt) this.syncMarkerTargets(prevRig, prevRt)
      }
    }
    this.selectedNodeId = nodeId
    if (nodeId) {
      const rig = this.markers.get(nodeId)
      if (rig?.focusRing) rig.focusRing.visible = true
      if (!hadSelection) this.prevView = this.captureView()
      if (rig) this.syncMarkerTargets(rig, this.runtime.get(nodeId)!)
      if (focus) this.focusNode(nodeId)
    } else if (focus && this.prevView) {
      this.tweenToView(this.prevView, 420)
      this.prevView = null
    }
    this.transitioning = true
    this.refreshTints()
    this.refreshDynamicLight()
    this.requestRender()
  }

  private focusNode(nodeId: string) {
    const rig = this.markers.get(nodeId)
    if (!rig) return
    if (this.walkActive) return
    const zoom = clamp(this.baseViewHeight / 4.6, 1.35, 6)
    this.tweenToView(
      { target: new THREE.Vector3(rig.center.x, 0.42, rig.center.z), theta: this.theta, phi: Math.min(this.phi, 0.82), zoom },
      460
    )
  }

  focusRoom(roomId: string) {
    const room = this.rooms.find((r) => r.roomId === roomId || r.nodeId === roomId)
    if (!room) return
    const zoom = clamp(this.baseViewHeight / (room.span * 1.2 + 1.4), 1.15, 6)
    this.tweenToView(
      {
        target: new THREE.Vector3(room.centerX, 0.4, room.centerZ),
        theta: this.theta,
        phi: Math.min(this.phi, 0.8),
        zoom
      },
      460
    )
    this.requestRender()
  }

  setFilter(allowed: Set<string> | null) {
    this.filterAllowed = allowed && allowed.size ? allowed : null
    this.showCameraCones = !!this.filterAllowed && this.filterAllowed.size === 1 && this.filterAllowed.has('camera')
    for (const [id, rig] of this.markers) {
      const rt = this.runtime.get(id)
      if (!rt) continue
      rt.dimmed = !!this.filterAllowed && !this.filterAllowed.has(rig.system)
      this.syncMarkerTargets(rig, rt)
    }
    this.transitioning = true
    this.refreshTints()
    this.refreshDynamicLight()
    this.requestRender()
  }

  setCutaway(on: boolean) {
    if (!this.cutawaySupported || !this.data) return
    this.cutaway = on
    this.applyCutaway(on)
    this.markShadowDirty()
    this.requestRender()
  }

  /** 剖切高度（米）：范围 0.40–2.60，默认 1.22；改变后重算墙体缩放并刷新阴影 */
  setCutHeight(heightM: number) {
    const h = Math.min(2.6, Math.max(0.4, Number(heightM) || 1.22))
    this.cutHeight = h
    this.applyCutaway(this.cutaway)
    this.markShadowDirty()
    this.requestRender()
  }

  /** 当前剖切高度（米） */
  getCutHeight(): number {
    return this.cutHeight
  }

  private applyCutaway(on: boolean) {
    if (!this.wallsGroup) return
    this.wallsGroup.scale.y = on ? this.cutHeight / this.wallHeight : 1
  }

  // ==================== 相机 ====================

  private captureView(): CamView {
    return { target: this.target.clone(), theta: this.theta, phi: this.phi, zoom: this.zoom }
  }

  private applyCompact(v: { target: any; theta: number; phi: number; zoom: number }) {
    this.target.copy(v.target)
    this.theta = v.theta
    this.phi = v.phi
    this.zoom = v.zoom
    this.applyOrbitCamera()
  }

  private tweenToView(v: { target: any; theta: number; phi: number; zoom: number }, dur = 450) {
    if (this.reducedMotion || dur <= 0) {
      this.tween = null
      this.applyCompact(v)
      return
    }
    this.tween = {
      t0: performance.now(),
      dur,
      from: this.captureView(),
      to: { target: v.target.clone(), theta: v.theta, phi: v.phi, zoom: v.zoom }
    }
    this.requestRender()
  }

  private cameraToOverview(immediate = false) {
    const cam = (this.manifest.cameras || []).find((c) => c.id === (this.manifest.ui?.default_camera_id || 'overview')) ||
      (this.manifest.cameras || [])[0]
    this.recomputeFit()
    if (!cam) {
      this.applyCompact({ target: new THREE.Vector3(0, 0.35, 0), theta: 0, phi: 0.86, zoom: 1 })
      return
    }
    const pos = new THREE.Vector3(cam.position[0], cam.position[1], cam.position[2])
    const tgt = new THREE.Vector3(cam.target[0], cam.target[1], cam.target[2])
    const d = pos.clone().sub(tgt)
    const len = Math.max(d.length(), 1e-3)
    const phi = clamp(Math.acos(clamp(d.y / len, -1, 1)), 0.22, 1.32)
    const theta = Math.atan2(d.x, d.z)
    const view = { target: tgt, theta, phi, zoom: cam.zoom || 1 }
    if (immediate) this.applyCompact(view)
    else this.tweenToView(view, 480)
  }

  resetView() {
    if (this.walkActive) return
    this.prevView = null
    this.cameraToOverview(false)
  }

  private recomputeFit() {
    const b = this.bounds
    const phi = 0.86
    const elevH = b.depth * Math.cos(phi) + b.height * Math.sin(phi) + 2.2
    const widthNeed = (b.width + 1.8) / Math.max(this.aspect, 0.3)
    this.baseViewHeight = Math.max(elevH, widthNeed, 6)
  }

  private applyOrbitCamera() {
    const cam = this.cameraOrbit
    if (!cam) return
    const halfH = this.baseViewHeight / 2
    const halfW = halfH * this.aspect
    cam.left = -halfW
    cam.right = halfW
    cam.top = halfH
    cam.bottom = -halfH
    cam.zoom = this.zoom
    const sinPhi = Math.sin(this.phi)
    const dir = new THREE.Vector3(Math.sin(this.theta) * sinPhi, Math.cos(this.phi), Math.cos(this.theta) * sinPhi)
    cam.position.copy(this.target).addScaledVector(dir, 90)
    cam.lookAt(this.target)
    cam.updateProjectionMatrix()
  }

  private applyWalkCamera() {
    const cam = this.cameraWalk
    if (!cam) return
    cam.position.set(this.walkX, 1.62, this.walkZ)
    cam.rotation.set(this.walkPitch, this.walkYaw, 0, 'YXZ')
    cam.updateMatrixWorld()
  }

  // ==================== 漫游 ====================

  enterWalk(): boolean {
    if (!this.ready || this.walkActive) return this.walkActive
    this.walkPrevView = this.captureView()
    this.walkWasCutaway = this.cutaway
    this.walkActive = true
    if (this.data) {
      this.applyCutaway(false)
      this.markShadowDirty()
    }
    if (this.labelsGroup) this.labelsGroup.visible = false
    // 起点：面积最大的房间中心，避开家具碰撞
    let startX = (this.bounds.minX + this.bounds.maxX) / 2
    let startZ = (this.bounds.minZ + this.bounds.maxZ) / 2
    let bestSpan = -1
    for (const room of this.rooms) {
      if (room.span > bestSpan) {
        bestSpan = room.span
        startX = room.centerX
        startZ = room.centerZ
      }
    }
    const resolved = this.resolveWalk(startX, startZ)
    this.walkX = resolved.x
    this.walkZ = resolved.z
    this.walkYaw = 0
    this.walkPitch = 0
    this.walkInput = { forward: false, back: false, left: false, right: false }
    this.cameraWalk.aspect = this.aspect || 1
    this.cameraWalk.updateProjectionMatrix()
    this.applyWalkCamera()
    this.requestRender()
    return true
  }

  exitWalk() {
    if (!this.walkActive) return
    this.walkActive = false
    this.keys.clear()
    this.dragMode = null
    if (this.labelsGroup) this.labelsGroup.visible = true
    if (this.data) {
      this.applyCutaway(this.walkWasCutaway)
      this.markShadowDirty()
    }
    if (this.walkPrevView) {
      this.tweenToView(this.walkPrevView, 0)
      this.walkPrevView = null
    } else {
      this.applyOrbitCamera()
    }
    this.requestRender()
  }

  setWalkInput(dir: 'forward' | 'back' | 'left' | 'right', pressed: boolean) {
    if (!this.walkActive) return
    this.walkInput[dir] = pressed
    if (pressed) this.requestRender()
  }

  private resolveWalk(nx: number, nz: number): { x: number; z: number } {
    let x = nx
    let z = nz
    const radius = 0.26
    for (let iter = 0; iter < 2; iter++) {
      for (const s of this.collision) {
        const vx = s.x2 - s.x1
        const vz = s.z2 - s.z1
        const l2 = vx * vx + vz * vz || 1e-6
        let t = ((x - s.x1) * vx + (z - s.z1) * vz) / l2
        t = clamp(t, 0, 1)
        const px = s.x1 + vx * t
        const pz = s.z1 + vz * t
        let dx = x - px
        let dz = z - pz
        let d = Math.hypot(dx, dz)
        const minD = radius + s.half
        if (d < minD) {
          if (d < 1e-4) {
            const l = Math.sqrt(l2)
            dx = -vz / l
            dz = vx / l
            d = 1
          }
          const push = (minD - d) / d
          x += dx * push
          z += dz * push
        }
      }
    }
    const b = this.bounds
    x = clamp(x, b.minX - 0.15, b.maxX + 0.15)
    z = clamp(z, b.minZ - 0.15, b.maxZ + 0.15)
    return { x, z }
  }

  private walkBusy(): boolean {
    if (!this.walkActive) return false
    return (
      this.walkInput.forward ||
      this.walkInput.back ||
      this.walkInput.left ||
      this.walkInput.right ||
      this.keys.has('KeyW') ||
      this.keys.has('KeyS') ||
      this.keys.has('KeyA') ||
      this.keys.has('KeyD') ||
      this.keys.has('ArrowUp') ||
      this.keys.has('ArrowDown') ||
      this.keys.has('ArrowLeft') ||
      this.keys.has('ArrowRight')
    )
  }

  // ==================== 事件 ====================

  private on(target: EventTarget, type: string, fn: any, opts?: any) {
    target.addEventListener(type, fn, opts)
    this.boundHandlers.push([target, type, fn, opts])
  }

  private bindEvents() {
    const c = this.canvas
    this.on(c, 'pointerdown', this.handlePointerDown)
    this.on(c, 'pointermove', this.handlePointerMove)
    this.on(c, 'pointerup', this.handlePointerUp)
    this.on(c, 'pointercancel', this.handlePointerUp)
    this.on(c, 'pointerleave', this.handlePointerLeave)
    this.on(c, 'wheel', this.handleWheel, { passive: false })
    this.on(c, 'contextmenu', (e: Event) => e.preventDefault())
    this.on(c, 'dblclick', this.handleDblClick)
    this.on(c, 'webglcontextlost', this.handleContextLost)
    this.on(window, 'keydown', this.handleKeyDown)
    this.on(window, 'keyup', this.handleKeyUp)
    this.on(window, 'blur', this.handleWindowBlur)
    this.resizeObs = new ResizeObserver(() => this.resize())
    this.resizeObs.observe(this.host)
  }

  private handleContextLost = (e: Event) => {
    e.preventDefault()
    if (!this.disposed) this.callbacks.onFallback('WebGL 上下文丢失，请重试')
  }

  private handleWindowBlur = () => {
    this.keys.clear()
    this.dragMode = null
    this.pointers.clear()
  }

  private isEditableTarget(target: EventTarget | null): boolean {
    const el = target as HTMLElement | null
    if (!el) return false
    const tag = el.tagName
    return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || el.isContentEditable === true
  }

  private handleKeyDown = (e: KeyboardEvent) => {
    if (!this.walkActive || this.isEditableTarget(e.target)) return
    const code = e.code
    if (['KeyW', 'KeyA', 'KeyS', 'KeyD', 'ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'ShiftLeft', 'ShiftRight'].includes(code)) {
      this.keys.add(code)
      if (code.startsWith('Arrow')) e.preventDefault()
      this.requestRender()
    }
  }

  private handleKeyUp = (e: KeyboardEvent) => {
    if (this.keys.delete(e.code)) this.requestRender()
  }

  private handlePointerDown = (e: PointerEvent) => {
    if (!this.ready) return
    this.canvas.focus?.({ preventScroll: true })
    this.pointers.set(e.pointerId, { x: e.clientX, y: e.clientY })
    try {
      this.canvas.setPointerCapture(e.pointerId)
    } catch {
      /* ignore */
    }
    if (this.pointers.size === 2) {
      this.dragMode = null
      this.pinchLast = this.pinchDistance()
      return
    }
    if (this.walkActive) {
      this.dragMode = 'look'
    } else if (e.button === 2 || e.button === 1 || (e.button === 0 && e.shiftKey)) {
      this.dragMode = 'pan'
    } else if (e.button === 0 || e.pointerType === 'touch') {
      this.dragMode = 'rotate'
    } else {
      this.dragMode = null
    }
    this.dragStart = { x: e.clientX, y: e.clientY, t: performance.now() }
    this.dragLast = { x: e.clientX, y: e.clientY }
    this.dragMoved = 0
  }

  private pinchDistance(): number {
    const pts = [...this.pointers.values()]
    if (pts.length < 2) return 0
    return Math.hypot(pts[0].x - pts[1].x, pts[0].y - pts[1].y)
  }

  private handlePointerMove = (e: PointerEvent) => {
    if (!this.ready) return
    if (this.pointers.has(e.pointerId)) {
      this.pointers.set(e.pointerId, { x: e.clientX, y: e.clientY })
    }
    // 双指捏合缩放
    if (this.pointers.size === 2) {
      const dist = this.pinchDistance()
      if (this.pinchLast > 0 && dist > 0 && !this.walkActive) {
        this.zoom = clamp(this.zoom * (dist / this.pinchLast), 0.5, 8)
        this.applyOrbitCamera()
        this.requestRender()
      }
      this.pinchLast = dist
      return
    }
    if (!this.dragMode) {
      // hover 拾取（节流）
      if (!this.walkActive && e.pointerType !== 'touch') {
        const now = performance.now()
        if (now - this.lastHoverCheck > 60) {
          this.lastHoverCheck = now
          const id = this.pickAt(e.clientX, e.clientY)
          if (id !== this.lastHoverId || id) {
            this.lastHoverId = id
            this.callbacks.onHover(id ? { nodeId: id, x: e.clientX, y: e.clientY } : null)
          }
        }
      }
      return
    }
    const dx = e.clientX - this.dragLast.x
    const dy = e.clientY - this.dragLast.y
    this.dragLast = { x: e.clientX, y: e.clientY }
    this.dragMoved += Math.abs(dx) + Math.abs(dy)
    if (this.dragMode === 'look') {
      this.walkYaw -= dx * 0.0034
      this.walkPitch = clamp(this.walkPitch - dy * 0.003, -1.05, 1.05)
      this.applyWalkCamera()
      this.requestRender()
    } else if (this.dragMode === 'rotate') {
      this.theta -= dx * 0.0052
      this.phi = clamp(this.phi - dy * 0.0042, 0.24, 1.34)
      this.tween = null
      this.applyOrbitCamera()
      this.requestRender()
    } else if (this.dragMode === 'pan') {
      const scale = (this.baseViewHeight / this.zoom / Math.max(this.viewportH, 1)) * 1.05
      const right = new THREE.Vector3(Math.cos(this.theta), 0, -Math.sin(this.theta))
      const forward = new THREE.Vector3(-Math.sin(this.theta), 0, -Math.cos(this.theta))
      this.target.addScaledVector(right, -dx * scale)
      this.target.addScaledVector(forward, dy * scale)
      this.tween = null
      this.applyOrbitCamera()
      this.requestRender()
    }
  }

  private handlePointerUp = (e: PointerEvent) => {
    const wasDrag = this.dragMode
    this.pointers.delete(e.pointerId)
    try {
      this.canvas.releasePointerCapture(e.pointerId)
    } catch {
      /* ignore */
    }
    if (this.pointers.size < 2) this.pinchLast = 0
    const moved = this.dragMoved
    const dt = performance.now() - this.dragStart.t
    this.dragMode = null
    if (wasDrag === 'rotate' && moved < 6 && dt < 400 && !this.walkActive) {
      const id = this.pickAt(e.clientX, e.clientY)
      this.callbacks.onPick(id)
    }
  }

  private handlePointerLeave = () => {
    this.lastHoverId = null
    this.callbacks.onHover(null)
  }

  private handleWheel = (e: WheelEvent) => {
    if (!this.ready || this.walkActive) return
    e.preventDefault()
    const delta = e.deltaMode === 1 ? e.deltaY * 16 : e.deltaY
    this.zoom = clamp(this.zoom * Math.exp(-delta * 0.0012), 0.5, 8)
    this.tween = null
    this.applyOrbitCamera()
    this.requestRender()
  }

  private handleDblClick = (e: MouseEvent) => {
    if (!this.ready || this.walkActive) return
    if (this.pickAt(e.clientX, e.clientY)) return
    this.cameraToOverview(false)
  }

  private pickAt(clientX: number, clientY: number): string | null {
    if (!this.pickables.length) return null
    const rect = this.canvas.getBoundingClientRect()
    if (!rect.width || !rect.height) return null
    const ndc = new THREE.Vector2(((clientX - rect.left) / rect.width) * 2 - 1, -((clientY - rect.top) / rect.height) * 2 + 1)
    const cam = this.walkActive ? this.cameraWalk : this.cameraOrbit
    this.raycaster.setFromCamera(ndc, cam)
    const hits = this.raycaster.intersectObjects(this.pickables, false)
    for (const h of hits) {
      const id = h.object?.userData?.twinNodeId
      if (!id) continue
      const rt = this.runtime.get(id)
      // 过滤/隐藏的设备不可被点中（否则清单里看不到却仍能弹详情）
      if (rt && (rt.dimmed || !rt.available)) continue
      const rig = this.markers.get(id)
      if (rig && !rig.group.visible) continue
      return id
    }
    return null
  }

  private resize() {
    if (!this.renderer || !this.host) return
    const w = Math.max(1, Math.floor(this.host.clientWidth || 1))
    const h = Math.max(1, Math.floor(this.host.clientHeight || 1))
    this.viewportW = w
    this.viewportH = h
    this.aspect = w / h
    this.renderer.setPixelRatio(this.dprForQuality())
    this.renderer.setSize(w, h, false)
    this.cameraWalk.aspect = this.aspect
    this.cameraWalk.updateProjectionMatrix()
    this.recomputeFit()
    this.applyOrbitCamera()
    this.requestRender()
  }

  // ==================== 渲染循环 ====================

  private requestRender() {
    this.needsRender = true
    this.ensureLoop()
  }

  private ensureLoop() {
    if (this.rafId || this.disposed) return
    this.lastT = performance.now()
    this.rafId = requestAnimationFrame(this.tick)
  }

  private tick = (now: number) => {
    this.rafId = 0
    if (this.disposed) return
    const dt = Math.min(0.05, Math.max(0.001, (now - this.lastT) / 1000))
    this.lastT = now
    const busy = this.step(now, dt)
    this.renderNow()
    if (busy || this.needsRender) {
      this.needsRender = false
      this.rafId = requestAnimationFrame(this.tick)
    }
  }

  private step(now: number, dt: number): boolean {
    let busy = false

    // 相机补间
    if (this.tween) {
      const tw = this.tween
      const p = clamp((now - tw.t0) / tw.dur, 0, 1)
      const e = easeOut(p)
      this.target.lerpVectors(tw.from.target, tw.to.target, e)
      this.theta = tw.from.theta + (tw.to.theta - tw.from.theta) * e
      this.phi = tw.from.phi + (tw.to.phi - tw.from.phi) * e
      this.zoom = tw.from.zoom + (tw.to.zoom - tw.from.zoom) * e
      this.applyOrbitCamera()
      if (p >= 1) this.tween = null
      busy = true
    }

    // 漫游移动
    if (this.walkActive) {
      let fwd = 0
      let strafe = 0
      if (this.walkInput.forward || this.keys.has('KeyW') || this.keys.has('ArrowUp')) fwd += 1
      if (this.walkInput.back || this.keys.has('KeyS') || this.keys.has('ArrowDown')) fwd -= 1
      if (this.walkInput.right || this.keys.has('KeyD') || this.keys.has('ArrowRight')) strafe += 1
      if (this.walkInput.left || this.keys.has('KeyA') || this.keys.has('ArrowLeft')) strafe -= 1
      if (fwd || strafe) {
        const len = Math.hypot(fwd, strafe) || 1
        fwd /= len
        strafe /= len
        const speed = this.keys.has('ShiftLeft') || this.keys.has('ShiftRight') ? 3.6 : 2.1
        const sinY = Math.sin(this.walkYaw)
        const cosY = Math.cos(this.walkYaw)
        const dx = (-sinY * fwd + cosY * strafe) * speed * dt
        const dz = (-cosY * fwd - sinY * strafe) * speed * dt
        const res = this.resolveWalk(this.walkX + dx, this.walkZ + dz)
        this.walkX = res.x
        this.walkZ = res.z
        this.applyWalkCamera()
        busy = true
      }
    }

    // 状态过渡
    if (this.transitioning) {
      const alpha = 1 - Math.exp(-dt * 9)
      let active = false
      const eps = 0.012
      for (const [nodeId, rig] of this.markers) {
        const rt = this.runtime.get(nodeId)
        if (!rt) continue
        rt.halo += (rt.haloTarget - rt.halo) * alpha
        rt.haloScale += (rt.haloScaleTarget - rt.haloScale) * alpha
        rt.emissive += (rt.emissiveTarget - rt.emissive) * alpha
        rt.color.lerp(rt.colorTarget, alpha)
        rt.curtain += (rt.curtainTarget - rt.curtain) * alpha
        rt.airflow += (rt.airflowTarget - rt.airflow) * alpha
        rt.airflowColor.lerp(rt.airflowColorTarget, alpha)
        if (
          Math.abs(rt.halo - rt.haloTarget) < eps &&
          Math.abs(rt.haloScale - rt.haloScaleTarget) < eps &&
          Math.abs(rt.emissive - rt.emissiveTarget) < eps &&
          Math.abs(rt.curtain - rt.curtainTarget) < eps &&
          Math.abs(rt.airflow - rt.airflowTarget) < eps &&
          Math.abs(rt.color.r - rt.colorTarget.r) < eps &&
          Math.abs(rt.color.g - rt.colorTarget.g) < eps &&
          Math.abs(rt.color.b - rt.colorTarget.b) < eps
        ) {
          rt.halo = rt.haloTarget
          rt.haloScale = rt.haloScaleTarget
          rt.emissive = rt.emissiveTarget
          rt.color.copy(rt.colorTarget)
          rt.curtain = rt.curtainTarget
          rt.airflow = rt.airflowTarget
          rt.airflowColor.copy(rt.airflowColorTarget)
        } else {
          active = true
        }
        this.applyRuntime(rig, rt)
        if (rig.cone) rig.cone.visible = rt.coneVisible
      }
      if (!active) this.transitioning = false
      busy = busy || active || this.transitioning
    }

    // 常驻动效：空调气流 / 告警脉冲（过渡结束后仍需持续，直到状态改变）
    if (!this.reducedMotion) {
      const t = now / 1000
      for (const [nodeId, rig] of this.markers) {
        const rt = this.runtime.get(nodeId)
        if (!rt) continue
        if (rt.airflow > 0.02 && rig.airflow) {
          rig.airflow.group.visible = true
          for (const plane of rig.airflow.planes) {
            const ph = (t * rt.airflowSpeed * 0.72 + plane.userData.phase) % 1
            plane.position.y = -0.08 - ph * 0.42
          }
          busy = true
        }
        if (rt.alert && rig.alertRing) {
          rig.alertRing.visible = true
          rig.alertRing.scale.setScalar(1 + 0.14 * Math.sin(now * 0.006))
          busy = true
        } else if (rig.alertRing && rig.alertRing.visible) {
          rig.alertRing.visible = false
        }
      }
    } else {
      for (const [nodeId, rig] of this.markers) {
        const rt = this.runtime.get(nodeId)
        if (!rt) continue
        if (rig.alertRing) rig.alertRing.visible = !!rt.alert
        if (rig.airflow) rig.airflow.group.visible = rt.airflow > 0.02
        if (rig.cone) rig.cone.visible = rt.coneVisible
      }
    }

    // 顶部机电：气流贴图滚动 + 灯带亮度过渡
    if (this.data) {
      const k = 1 - Math.exp(-dt * 4.5)
      const dh = this.ceilingHvacTarget - this.ceilingHvacMix
      const dl = this.ceilingLightTarget - this.ceilingLightMix
      if (Math.abs(dh) > 0.004) {
        this.ceilingHvacMix += dh * k
        busy = true
      } else {
        this.ceilingHvacMix = this.ceilingHvacTarget
      }
      if (Math.abs(dl) > 0.004) {
        this.ceilingLightMix += dl * k
        busy = true
      } else {
        this.ceilingLightMix = this.ceilingLightTarget
      }
      const cf = this.data.ceilingFlow
      if (cf) {
        if (this.reducedMotion) {
          cf.mat.opacity = this.ceilingHvacMix > 0.5 ? 0.34 : 0
        } else {
          cf.mat.opacity = this.ceilingHvacMix * 0.42
          if (this.ceilingHvacMix > 0.02) {
            cf.map.offset.y = (cf.map.offset.y - dt * cf.speed) % 1
            busy = true
          }
        }
      }
      const lm = this.data.ceilingLightMat
      if (lm) {
        lm.emissiveIntensity = 0.16 + this.ceilingLightMix * 1.15
      }
    }

    // 选中环脉动
    if (this.selectedNodeId && !this.reducedMotion) {
      const rig = this.markers.get(this.selectedNodeId)
      if (rig?.focusRing) {
        rig.focusRing.scale.setScalar(1 + 0.07 * Math.sin(now * 0.004))
        busy = true
      }
    }

    // 路径流动
    if (this.paths.length && !this.reducedMotion) {
      for (const p of this.paths) {
        if (p.style === 'static') continue
        let activePath = true
        if (p.sourceEntity) {
          let active = false
          for (const [nodeId, entity] of this.entityByNode) {
            if (entity !== p.sourceEntity) continue
            const rt = this.runtime.get(nodeId)
            if (rt?.on) {
              active = true
              break
            }
          }
          activePath = active
        }
        if (activePath) {
          p.mat.opacity = 0.42 + 0.34 * Math.abs(Math.sin(now * 0.0022))
          busy = true
        } else {
          p.mat.opacity = 0.1
        }
      }
    }

    return busy
  }

  private applyRuntime(rig: MarkerRig, rt: MarkerRuntime) {
    if (rig.halo) {
      rig.halo.visible = rt.halo > 0.01
      rig.halo.material.opacity = rt.halo
      rig.halo.scale.setScalar(rig.haloBaseSize * rt.haloScale)
      rig.halo.material.color.copy(rt.color)
    }
    if (rig.glowMat) {
      rig.glowMat.emissiveIntensity = rt.emissive
      rig.glowMat.emissive.copy(rt.color)
    }
    if (rig.curtain) {
      rig.curtain.scale.x = rt.curtain
    }
    if (rig.airflow) {
      const visible = rt.airflow > 0.02
      rig.airflow.group.visible = visible
      rig.airflow.mat.opacity = rt.airflow * 0.55
      rig.airflow.mat.color.copy(rt.airflowColor)
    }
  }

  private renderNow() {
    if (!this.renderer || !this.scene) return
    const cam = this.walkActive ? this.cameraWalk : this.cameraOrbit
    this.renderer.info.reset()
    this.renderer.render(this.scene, cam)
    const r = this.renderer.info.render
    this.lastFrameStats = { calls: Number(r.calls) || 0, triangles: Number(r.triangles) || 0 }
  }

  // ==================== GLB 导入 / 导出 ====================

  /** 导入 GLB + TwinManifest（替换当前内容）；失败会 throw，原场景保留 */
  async loadImported(manifest: TwinManifest, glbBuffer: ArrayBuffer): Promise<TwinDiagnostic[]> {
    await loadThreeKit()
    const loader = new GLTFLoader()
    const gltf: any = await new Promise((resolve, reject) => {
      try {
        loader.parse(glbBuffer, '', resolve, reject)
      } catch (err) {
        reject(err)
      }
    })
    if (!gltf?.scene) throw new Error('GLB 文件不包含场景节点')
    if (this.disposed) return []
    const diagnostics: TwinDiagnostic[] = []

    // 先清理旧内容，再装载 GLB
    this.disposeContent()
    this.manifest = manifest
    this.mode = 'glb'
    this.cutawaySupported = false
    this.indexManifest()
    const root = gltf.scene
    const scale = Number(manifest.scene?.scale) || 1
    root.scale.setScalar(scale)
    root.name = `TwinGLB_${manifest.id}`
    root.traverse((obj: any) => {
      if (obj.isMesh) {
        obj.castShadow = true
        obj.receiveShadow = true
      }
    })
    this.contentRoot = root
    this.scene.add(root)
    root.updateMatrixWorld(true)

    const bounds = this.computeGlbBounds(root)
    this.updateLightsForBounds(bounds)
    this.markers = new Map()
    this.runtime = new Map()
    this.pickables = []
    this.rooms = []
    this.collision = []
    this.paths = []

    const bindingsByNode = new Map<string, any>()
    for (const b of manifest.bindings || []) bindingsByNode.set(b.node_id, b)
    const labelsGroup = new THREE.Group()
    labelsGroup.name = 'RoomLabels'
    root.add(labelsGroup)
    this.labelsGroup = labelsGroup

    let missing = 0
    for (const node of manifest.nodes) {
      if (node.kind === 'room') continue
      const obj = root.getObjectByName(node.mesh_node)
      if (!obj) {
        missing++
        diagnostics.push({ level: 'warn', path: `nodes.${node.id}`, message: `GLB 中未找到节点 ${node.mesh_node}` })
        continue
      }
      const box = new THREE.Box3().setFromObject(obj)
      if (box.isEmpty()) continue
      const center = box.getCenter(new THREE.Vector3())
      const b = bindingsByNode.get(node.id)
      const adapter = b?.adapter || 'switch'
      const itemId = b?.options?.item_id != null ? String(b.options.item_id) : null
      const rig = createMarkerRig({
        node,
        adapter,
        system: this.systems[node.id] || 'control_panel',
        itemId,
        x: center.x,
        y: center.y,
        z: center.z,
        pickRadius: node.pick_radius,
        lib: this.lib!,
        extraDispose: this.extraDispose,
        standalone: true
      })
      this.scene.add(rig.group)
      this.markers.set(node.id, rig)
      this.runtime.set(node.id, this.makeRuntime())
      this.pickables.push(rig.pick)
    }
    if (missing > 0) {
      diagnostics.push({
        level: 'warn',
        path: 'scene.glb',
        message: `${missing} 个 manifest 节点在 GLB 中没有同名网格，相关设备不会出现在 3D 中`
      })
    }

    // 房间标签（挂到 Room_* 节点包围盒顶部；找不到时退回房间相机 target）
    for (const room of manifest.rooms || []) {
      const roomNode = (manifest.nodes || []).find((n) => n.kind === 'room' && n.id === room.id)
      let pos: any = null
      if (roomNode) {
        const obj = root.getObjectByName(roomNode.mesh_node)
        if (obj) {
          const box = new THREE.Box3().setFromObject(obj)
          if (!box.isEmpty()) {
            const c = box.getCenter(new THREE.Vector3())
            pos = new THREE.Vector3(c.x, box.max.y + 0.45, c.z)
          }
        }
      }
      if (!pos) {
        const cam = (manifest.cameras || []).find((c) => c.room_id === room.id)
        if (cam) pos = new THREE.Vector3(cam.target[0], cam.target[1] + 1.25, cam.target[2])
      }
      if (pos) {
        const label = makeRoomLabel(room.name, Number(room.area_m2) || 0)
        label.position.copy(pos)
        labelsGroup.add(label)
        this.extraDispose.push(() => {
          label.material?.map?.dispose?.()
          label.material?.dispose?.()
        })
        // 记录房间信息：诊断面板计数 / 搜索定位 / focusRoom 在 GLB 模式下同样可用
        this.rooms.push({
          roomId: room.id,
          nodeId: room.id,
          name: room.name,
          areaSqm: Number(room.area_m2) || 0,
          color: room.color || '#6fa8ff',
          centerX: pos.x,
          centerZ: pos.z,
          span: 2.6,
          tint: null,
          label,
          nodeGroup: null
        })
      }
    }

    // 路径
    for (const p of manifest.paths || []) {
      if (!Array.isArray(p.points) || p.points.length < 2 || p.visible === false) continue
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
      root.add(mesh)
      this.paths.push({ id: p.id, mesh, mat, style: p.style || 'static', sourceEntity: p.source_entity || null })
      this.extraDispose.push(() => {
        tubeGeo.dispose?.()
        mat.dispose?.()
      })
    }

    this.bounds = bounds
    this.wallHeight = bounds.height || 2.8
    this.selectedNodeId = null
    this.prevView = null
    this.cutaway = false
    this.recomputeFit()
    this.cameraToOverview(true)
    this.applyStates(this.plan?.items || [])
    this.markShadowDirty()
    this.requestRender()
    return diagnostics
  }

  private computeGlbBounds(root: any): BoundsInfo {
    const box = new THREE.Box3().setFromObject(root)
    if (box.isEmpty()) {
      return { minX: -4, maxX: 4, minZ: -3, maxZ: 3, width: 8, depth: 6, height: 2.8 }
    }
    return {
      minX: box.min.x,
      maxX: box.max.x,
      minZ: box.min.z,
      maxZ: box.max.z,
      width: Math.max(1, box.max.x - box.min.x),
      depth: Math.max(1, box.max.z - box.min.z),
      height: Math.max(1, box.max.y - Math.min(0, box.min.y))
    }
  }

  /** 恢复为方案自动生成的程序化户型 */
  restoreAutoPlan() {
    if (!this.plan) return
    if (this.mode === 'procedural' && this.manifest === this.autoManifest) return
    this.cutaway = true
    this.cutawaySupported = true
    this.rebuildPlan(this.autoManifest, this.plan, this.systems)
  }

  /** 导出当前 3D 画面为 JPEG Data URL（用于固定 PPT 的 3D 页快照） */
  captureSnapshot(width = 1600, height = 900, quality = 0.9): string | null {
    if (!this.renderer || !this.scene) return null
    try {
      this.renderNow()
      const src = this.renderer.domElement
      if (!src || !src.width || !src.height) return null
      const canvas = document.createElement('canvas')
      canvas.width = width
      canvas.height = height
      const ctx = canvas.getContext('2d')
      if (!ctx) return null
      ctx.fillStyle = '#e7edf4'
      ctx.fillRect(0, 0, width, height)
      const sw = src.width
      const sh = src.height
      const scale = Math.max(width / sw, height / sh)
      const dw = sw * scale
      const dh = sh * scale
      ctx.drawImage(src, (width - dw) / 2, (height - dh) / 2, dw, dh)
      return canvas.toDataURL('image/jpeg', quality)
    } catch {
      return null
    }
  }

  /** 导出当前方案（程序化）为 GLB + 对应 manifest */
  async exportScene(): Promise<{ glb: Blob; manifest: TwinManifest } | null> {
    if (!this.plan || !this.lib) return null
    return exportGlbScene({
      manifest: this.autoManifest,
      floorplan: this.plan.floorplan,
      rooms: this.plan.rooms,
      items: this.plan.items,
      walls: this.plan.walls,
      itemRoom: this.plan.itemRoom,
      systems: this.systems,
      lib: this.lib
    })
  }

  /** 应用新的方案数据（同一楼层内房间/点位保存后的热更新） */
  updatePlanData(plan: TwinPlanInput, manifest: TwinManifest, systems: Record<string, string>) {
    this.autoManifest = manifest
    if (this.mode === 'glb') {
      this.plan = plan
      this.applyStates(plan.items)
      return
    }
    const keepView = this.captureView()
    const keepSelected = this.selectedNodeId
    this.disposeContent()
    this.manifest = manifest
    this.plan = plan
    this.systems = systems || {}
    this.indexManifest()
    this.mode = 'procedural'
    this.cutawaySupported = true
    const data = buildPlanScene({
      manifest,
      floorplan: plan.floorplan,
      rooms: plan.rooms,
      items: plan.items,
      walls: plan.walls,
      itemRoom: plan.itemRoom,
      systems: this.systems,
      lib: this.lib!,
      style: this.forcedStyle,
      officeKit: this.officeKit,
      deviceModels: this.deviceModels
    })
    this.data = data
    this.contentRoot = data.root
    this.scene.add(data.root)
    this.wallsGroup = data.wallsGroup
    this.updateLightsForBounds(data.bounds)
    this.syncFromData(data)
    this.applyCutaway(this.cutaway)
    this.recomputeFit()
    this.applyCompact(keepView)
    this.applyStates(plan.items)
    if (keepSelected && this.markers.has(keepSelected)) {
      this.selectedNodeId = keepSelected
      const rig = this.markers.get(keepSelected)!
      if (rig.focusRing) rig.focusRing.visible = true
    }
    this.markShadowDirty()
    this.applyStates(plan.items)
    this.requestRender()
  }

  /** 仅更新场景外观配置（下次 rebuildPlan / updatePlanData 生效） */
  setLook(style?: 'home' | 'office', officeKit?: any) {
    this.forcedStyle = style
    this.officeKit = officeKit || null
  }

  /** 切换场景风格 / 注入办公家具套件（保持当前方案，重建几何） */
  applyLook(style?: 'home' | 'office', officeKit?: any) {
    this.setLook(style, officeKit)
    if (!this.ready || !this.plan) return
    this.cutawaySupported = true
    this.rebuildPlan(this.autoManifest, this.plan, this.systems)
  }

  /** 当前实际生效的场景风格（由几何层回填） */
  getStyle(): 'home' | 'office' | null {
    return this.data?.style || null
  }

  /** 更新设备造型偏好（保持相机视角，重建当前楼层几何） */
  setDeviceModels(models: Record<string, string>) {
    this.deviceModels = { ...(models || {}) }
    if (!this.ready || !this.plan || this.mode !== 'procedural') return
    this.updatePlanData(this.plan, this.manifest, this.systems)
  }

  setQuality(q: 'low' | 'medium' | 'high') {
    if (q === this.quality) return
    this.quality = q
    if (this.renderer) {
      this.renderer.setPixelRatio(this.dprForQuality())
      this.resize()
    }
    this.refreshDynamicLight()
    this.requestRender()
  }

  // ==================== 统计 / 销毁 ====================

  getStats() {
    const mem = this.renderer?.info?.memory || {}
    return {
      calls: this.lastFrameStats.calls,
      triangles: this.lastFrameStats.triangles,
      geometries: Number(mem.geometries) || 0,
      textures: Number(mem.textures) || 0,
      mode: this.mode,
      camera: this.walkActive ? 'walk' : 'orbit',
      devices: [...this.markers.values()].filter((m) => m.adapter !== 'room').length,
      rooms: this.rooms.length,
      style: this.data?.style || null,
      hasCeiling: !!this.data?.ceilingGroup
    }
  }

  isWalkActive(): boolean {
    return this.walkActive
  }

  isCutawaySupported(): boolean {
    return this.cutawaySupported && this.mode === 'procedural'
  }

  getRoomLabelPosition(roomId: string) {
    const room = this.rooms.find((r) => r.roomId === roomId)
    return room ? { x: room.centerX, z: room.centerZ } : null
  }

  dispose() {
    if (this.disposed) return
    this.disposed = true
    if (this.rafId) cancelAnimationFrame(this.rafId)
    this.rafId = 0
    this.resizeObs?.disconnect()
    this.resizeObs = null
    for (const [target, type, fn, opts] of this.boundHandlers) {
      try {
        target.removeEventListener(type, fn, opts)
      } catch {
        /* ignore */
      }
    }
    this.boundHandlers = []
    try {
      this.disposeContent()
    } catch {
      /* ignore */
    }
    try {
      this.envRT?.dispose?.()
      this.pmrem?.dispose?.()
    } catch {
      /* ignore */
    }
    try {
      this.lib?.dispose()
    } catch {
      /* ignore */
    }
    try {
      this.renderer?.dispose?.()
      this.renderer?.forceContextLoss?.()
    } catch {
      /* ignore */
    }
    if (this.canvas?.parentNode) this.canvas.parentNode.removeChild(this.canvas)
    this.canvas = null
    this.renderer = null
    this.scene = null
  }
}