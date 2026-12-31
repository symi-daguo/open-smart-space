/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 3D 空间包视口引擎（v1.0.14）
 *
 * 与 plan/twin 链路解耦：独立懒加载 three 0.187，真实 GLB 经鉴权接口拉取
 * ArrayBuffer → 临时 Blob URL → GLTFLoader 加载；切换模式 / 卸载时统一释放
 * 几何体、材质、纹理与对象 URL，避免显存泄漏与悬空引用。
 *
 * 双模式：
 *  - model（完整模型）：assetRef 非空的对象加载真实 GLB；assetRef 为空的对象只画轻量标记，
 *    绝不请求不存在的模型文件；
 *  - marker（轻量标记）：所有对象只画轻量标记，0 个 GLB 请求。
 */
import { loadThreeKit } from '@/views/saas/plan/twin/three'
import { probeWebgl2, type WebglStageState } from './webglSupport'

import type { Space3dObject, Space3dPackageDetail, Space3dTransform } from '@/api/saas/iot/space3d'

export type Space3dViewMode = 'model' | 'marker'

interface StageCallbacks {
  onPick?: (objectId: string | null) => void
  onStats?: (stats: {
    glbRequested: number
    glbLoaded: number
    objectCount: number
    shellSource?: string
    shellWallCount?: number
    shellZoneCount?: number
  }) => void
  onError?: (message: string) => void
  /** WebGL2 不可用 / 上下文丢失 / 上下文恢复通知；失败不抛异常，由页面渲染降级空态 */
  onFallback?: (state: WebglStageState, reason: string) => void
}

interface ShellInfo {
  source: 'shell_glb' | 'shell_walls' | 'zone_bounds' | 'none'
  wallCount: number
  zoneCount: number
}

interface StageNode {
  object: Space3dObject
  group: any
  modelHolder: any
  markerHolder: any
  glbUrl?: string
  gltf?: any
}

const MARKER_COLOR: Record<string, number> = {
  physical: 0x4f8ef7,
  virtual_light_group: 0xf5a623,
  anchor: 0x8a94a6
}

export class Space3dStage {
  private host: HTMLElement
  private cb: StageCallbacks

  private T: any = null
  private disposed = false
  private renderer: any = null
  private scene: any = null
  private camera: any = null
  private controls: any = null
  private raycaster: any = null
  private pmrem: any = null
  private envRT: any = null
  private observer: ResizeObserver | null = null
  private rafId = 0
  private resizeTimer: any = null

  private nodes = new Map<string, StageNode>()
  private urlCache = new Map<string, string>()
  private packageDetail: Space3dPackageDetail | null = null
  private shellGroup: any = null
  private shellVisible = true
  private shellLoadSeq = 0
  private shellInfo: ShellInfo = { source: 'none', wallCount: 0, zoneCount: 0 }

  private glbRequested = 0
  private glbLoaded = 0

  private downX = 0
  private downY = 0

  /** WebGL2 探测结果与运行时上下文状态；false 时不创建渲染器、不启动渲染循环 */
  private webglAvailable = true
  private contextLost = false
  private contextLostHandler: ((e: Event) => void) | null = null
  private contextRestoredHandler: ((e: Event) => void) | null = null

  private assetFetcher: (path: string) => Promise<unknown> = async () => new ArrayBuffer(0)

  constructor(host: HTMLElement, callbacks: StageCallbacks) {
    this.host = host
    this.cb = callbacks
  }

  /** 注入资产拉取器（走鉴权接口） */
  setAssetFetcher(fn: (path: string) => Promise<unknown>): void {
    this.assetFetcher = fn
  }

  // ==================== 初始化 ====================

  async init(): Promise<void> {
    await loadThreeKit()
    // three 0.187 打包 chunk 只有具名导出、没有 default：必须直接取命名空间，
    // 不能用 threeMod.default（否则 new THREE.WebGLRenderer 抛 TypeError）。
    const THREE: any = await import('three')
    this.T = THREE
    const { OrbitControls } = await import('three/examples/jsm/controls/OrbitControls.js')
    const { RoomEnvironment } = await import('three/examples/jsm/environments/RoomEnvironment.js')
    if (this.disposed) return

    // 先探测 WebGL2：three 0.187 WebGLRenderer 强依赖 WebGL2；探测不到上下文时
    // 不创建渲染器、不启动循环，通过 onFallback 通知页面渲染降级空态，避免空白舞台。
    const probe = probeWebgl2(typeof document !== 'undefined' ? document.createElement('canvas') : null)
    if (!probe.supported) {
      this.webglAvailable = false
      this.cb.onFallback?.('unavailable', probe.reason || '当前浏览器未提供可用的 WebGL2 上下文')
      return
    }

    let renderer: any
    try {
      renderer = new THREE.WebGLRenderer({
        antialias: true,
        alpha: true,
        powerPreference: 'high-performance',
        preserveDrawingBuffer: false
      })
    } catch (err: any) {
      this.webglAvailable = false
      this.cb.onFallback?.(
        'unavailable',
        err?.message || err?.type || 'WebGL 渲染器创建失败，当前环境可能不支持 WebGL2'
      )
      return
    }
    this.renderer = renderer
    this.renderer.outputColorSpace = THREE.SRGBColorSpace
    this.renderer.toneMapping = THREE.ACESFilmicToneMapping
    this.renderer.toneMappingExposure = 1.02
    this.renderer.shadowMap.enabled = true
    this.renderer.shadowMap.type = THREE.PCFSoftShadowMap
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
    const canvas = this.renderer.domElement
    canvas.style.display = 'block'
    canvas.style.width = '100%'
    canvas.style.height = '100%'
    canvas.style.touchAction = 'none'
    canvas.style.outline = 'none'
    canvas.setAttribute('aria-label', '3D 空间视口画布')
    this.host.appendChild(canvas)
    this.bindContextEvents(canvas)

    this.scene = new THREE.Scene()
    this.scene.background = null

    this.camera = new THREE.PerspectiveCamera(50, 1, 0.05, 400)
    this.camera.position.set(6, 5, 8)

    this.controls = new OrbitControls(this.camera, canvas)
    this.controls.enableDamping = true
    this.controls.dampingFactor = 0.08
    this.controls.maxPolarAngle = Math.PI / 2 - 0.02
    this.controls.target.set(0, 0.4, 0)

    // 程序化室内环境反射，不依赖外部 HDR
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

    const hemi = new THREE.HemisphereLight(0xffffff, 0xd5dde8, 0.55)
    this.scene.add(hemi)
    const dir = new THREE.DirectionalLight(0xfff6e8, 1.6)
    dir.position.set(6, 10, 4)
    dir.castShadow = true
    dir.shadow.mapSize.set(1024, 1024)
    dir.shadow.bias = -0.0005
    dir.shadow.normalBias = 0.025
    this.scene.add(dir)
    this.scene.add(dir.target)

    // 地面参考网格（轻量，不承担建模）
    const grid = new THREE.GridHelper(20, 40, 0xc9d4e3, 0xe6ecf3)
    grid.position.y = 0
    this.scene.add(grid)

    this.raycaster = new THREE.Raycaster()
    this.shellGroup = new THREE.Group()
    this.shellGroup.name = 'space3d-shell'
    this.scene.add(this.shellGroup)

    this.bindPointer(canvas)
    this.observer = new ResizeObserver(() => this.scheduleResize())
    this.observer.observe(this.host)
    this.resize()
    this.loop()
  }

  // ==================== 数据装配 ====================

  /** 载入包详情并按当前模式重建视口 */
  async setPackage(detail: Space3dPackageDetail, mode: Space3dViewMode): Promise<void> {
    this.packageDetail = detail
    this.clearNodes()
    this.clearShell()
    this.glbRequested = 0
    this.glbLoaded = 0
    if (!this.scene) {
      this.emitStats()
      return
    }

    this.buildShell(detail)

    const THREE = this.T
    for (const object of detail.objects || []) {
      const group = new THREE.Group()
      group.userData.objectId = object.objectId
      const node: StageNode = {
        object,
        group,
        modelHolder: new THREE.Group(),
        markerHolder: new THREE.Group()
      }
      group.add(node.modelHolder)
      group.add(node.markerHolder)
      this.scene.add(group)
      this.applyTransform(node, object.transform)
      this.nodes.set(object.objectId, node)

      if (mode === 'model' && object.assetRef) {
        void this.loadModel(node, object)
      } else {
        this.buildMarker(node, object)
      }
    }
    this.frameCamera()
    this.emitStats()
  }

  /** 清空当前包（删除 / 切换空包时调用） */
  clear(): void {
    this.packageDetail = null
    this.glbRequested = 0
    this.glbLoaded = 0
    this.clearNodes()
    this.clearShell()
    this.emitStats()
  }

  /** 切换模式：清空后按新模式重建 */
  async setMode(mode: Space3dViewMode): Promise<void> {
    if (!this.packageDetail) return
    await this.setPackage(this.packageDetail, mode)
  }

  /** 显隐墙体/户型壳层 */
  setShellVisible(visible: boolean): void {
    this.shellVisible = visible
    this.applyShellVisibility()
  }

  /** 列表筛选：按房间 / 分区控制可见性 */
  setFilter(filter: { roomId?: string; zoneId?: string } | null): void {
    this.nodes.forEach((node) => {
      let visible = true
      if (filter?.roomId) visible = visible && node.object.roomId === filter.roomId
      if (filter?.zoneId) visible = visible && node.object.zoneId === filter.zoneId
      node.group.visible = visible
    })
  }

  /** 选中高亮 */
  select(objectId: string | null): void {
    this.nodes.forEach((node) => {
      const active = node.object.objectId === objectId
      this.applyHighlight(node, active)
    })
    if (objectId) this.focusNode(objectId)
  }

  /** 局部应用 transform 覆盖（保存成功后回写视口） */
  applyTransformToNode(objectId: string, transform?: Space3dTransform): void {
    const node = this.nodes.get(objectId)
    if (!node) return
    this.applyTransform(node, transform)
  }

  // ==================== 内部：墙体 / 户型壳层 ====================

  private buildShell(detail: Space3dPackageDetail): void {
    const shellGroup = this.shellGroup
    if (!this.T || !shellGroup) return
    this.shellLoadSeq += 1
    const seq = this.shellLoadSeq
    const manifest: any = detail.manifest || {}
    const shellCfg: any = manifest.shell && typeof manifest.shell === 'object' ? manifest.shell : {}
    const mode = typeof shellCfg.mode === 'string' ? shellCfg.mode : 'auto'
    const effectiveMode = mode || 'auto'
    const validZones = this.validZoneBounds(manifest.zones)

    if (effectiveMode === 'none') {
      this.shellInfo = { source: 'none', wallCount: 0, zoneCount: validZones.length }
      return
    }

    const height = this.numberOr(shellCfg.height_m, 2.8)
    const thickness = this.numberOr(shellCfg.wall_thickness_m, 0.1)
    const glb = shellCfg.glb || shellCfg.asset_ref
    const hasGlb = typeof glb === 'string' && glb.trim().length > 0
    const walls = Array.isArray(shellCfg.walls)
      ? shellCfg.walls.filter((w: any) => w && ['x1', 'z1', 'x2', 'z2'].every((k) => typeof w[k] === 'number' && Number.isFinite(w[k])))
      : []

    const useGlb = effectiveMode === 'glb' || (effectiveMode === 'auto' && hasGlb)
    const useWalls = !useGlb && (effectiveMode === 'walls' || (effectiveMode === 'auto' && walls.length > 0))
    const useZones = !useGlb && !useWalls && (effectiveMode === 'zones' || effectiveMode === 'auto')

    if (useGlb) {
      if (hasGlb) {
        this.shellInfo = { source: 'shell_glb', wallCount: 1, zoneCount: validZones.length }
        void this.loadShellGlb(glb.trim(), seq, validZones, height, thickness)
      } else {
        this.shellInfo = { source: 'none', wallCount: 0, zoneCount: validZones.length }
      }
      return
    }

    if (useWalls) {
      if (walls.length) {
        const count = this.buildShellFromWalls(walls, height, thickness)
        this.shellInfo = { source: 'shell_walls', wallCount: count, zoneCount: validZones.length }
      } else {
        this.shellInfo = { source: 'none', wallCount: 0, zoneCount: validZones.length }
      }
      this.applyShellVisibility()
      return
    }

    if (useZones && validZones.length) {
      const count = this.buildShellFromZones(validZones, height, thickness)
      this.shellInfo = { source: 'zone_bounds', wallCount: count, zoneCount: validZones.length }
    } else {
      this.shellInfo = { source: 'none', wallCount: 0, zoneCount: validZones.length }
    }
    this.applyShellVisibility()
  }

  private async loadShellGlb(glbPath: string, seq: number, validZones: any[], height: number, thickness: number): Promise<void> {
    try {
      const raw: any = await this.assetFetcher(glbPath)
      if (this.disposed || seq !== this.shellLoadSeq || !this.shellGroup) return
      let buffer: ArrayBuffer
      if (raw instanceof ArrayBuffer) buffer = raw
      else if (raw instanceof Blob) buffer = await raw.arrayBuffer()
      else if (raw?.buffer instanceof ArrayBuffer) buffer = raw.buffer
      else throw new Error('壳层资产不是有效的二进制数据')
      if (!buffer.byteLength) throw new Error('壳层资产内容为空')

      const { GLTFLoader } = await import('three/examples/jsm/loaders/GLTFLoader.js')
      if (this.disposed || seq !== this.shellLoadSeq || !this.shellGroup) return
      const loader = new GLTFLoader()
      await new Promise<void>((resolve, reject) => {
        loader.parse(
          buffer,
          '',
          (gltf: any) => {
            if (this.disposed || seq !== this.shellLoadSeq || !this.shellGroup) {
              resolve()
              return
            }
            this.shellGroup.add(gltf.scene)
            resolve()
          },
          (err: any) => reject(err)
        )
      })
      if (this.disposed || seq !== this.shellLoadSeq) return
      this.applyShellVisibility()
      this.frameCamera()
      this.emitStats()
    } catch (err: any) {
      if (this.disposed || seq !== this.shellLoadSeq) return
      if (validZones.length) {
        const count = this.buildShellFromZones(validZones, height, thickness)
        this.shellInfo = { source: 'zone_bounds', wallCount: count, zoneCount: validZones.length }
        this.applyShellVisibility()
        this.frameCamera()
        this.emitStats()
      } else {
        this.shellInfo = { source: 'none', wallCount: 0, zoneCount: 0 }
        this.emitStats()
      }
      const detail = err?.message || err?.type || '资源不可用'
      this.cb.onError?.(`壳层 GLB（${glbPath}）加载失败，已回退为分区边界墙体：${detail}`)
    }
  }

  private buildShellFromZones(zones: any[], height: number, thickness: number): number {
    const THREE = this.T
    if (!THREE || !this.shellGroup) return 0
    const palette = [0xdbe7f6, 0xdfeee2, 0xf2e9d9, 0xe9e1f5, 0xd8edf3, 0xf4e1e6, 0xe7f0da]
    const wallMat = new THREE.MeshStandardMaterial({
      color: 0xc3d2e5,
      roughness: 0.9,
      metalness: 0.02,
      transparent: true,
      opacity: 0.78
    })
    const segments = new Set<string>()
    const floors = new Set(zones.map((z) => z.zone?.floor_name || z.zone?.floor_id).filter(Boolean))
    const multiFloor = floors.size > 1

    zones.forEach((z, idx) => {
      const dx = z.x1 - z.x0
      const dz = z.z1 - z.z0
      const slab = new THREE.Mesh(
        new THREE.BoxGeometry(dx, 0.06, dz),
        new THREE.MeshStandardMaterial({ color: palette[idx % palette.length], roughness: 0.94, metalness: 0 })
      )
      slab.position.set((z.x0 + z.x1) / 2, -0.03, (z.z0 + z.z1) / 2)
      slab.receiveShadow = true
      slab.userData.shell = true
      this.shellGroup.add(slab)

      const edges: number[][] = [
        [z.x0, z.z0, z.x1, z.z0],
        [z.x1, z.z0, z.x1, z.z1],
        [z.x1, z.z1, z.x0, z.z1],
        [z.x0, z.z1, z.x0, z.z0]
      ]
      edges.forEach(([ax, az, bx, bz]) => {
        const a = `${ax.toFixed(2)},${az.toFixed(2)}`
        const b = `${bx.toFixed(2)},${bz.toFixed(2)}`
        const key = a <= b ? `${a}|${b}` : `${b}|${a}`
        if (segments.has(key)) return
        segments.add(key)
        this.addWallSegment(ax, az, bx, bz, height, thickness, wallMat)
      })

      const zoneName = z.zone?.name || z.zone?.zone_id
      if (zoneName) {
        const labelText = multiFloor && z.zone?.floor_name ? `${z.zone.floor_name} · ${zoneName}` : String(zoneName)
        const sprite = this.makeLabelSprite(labelText)
        if (sprite) {
          sprite.position.set((z.x0 + z.x1) / 2, 0.75, (z.z0 + z.z1) / 2)
          this.shellGroup.add(sprite)
        }
      }
    })
    return segments.size
  }

  private buildShellFromWalls(walls: any[], defaultHeight: number, defaultThickness: number): number {
    const THREE = this.T
    if (!THREE || !this.shellGroup) return 0
    const wallMat = new THREE.MeshStandardMaterial({
      color: 0xc3d2e5,
      roughness: 0.9,
      metalness: 0.02,
      transparent: true,
      opacity: 0.78
    })
    let minX = Infinity
    let maxX = -Infinity
    let minZ = Infinity
    let maxZ = -Infinity
    walls.forEach((w) => {
      minX = Math.min(minX, w.x1, w.x2)
      maxX = Math.max(maxX, w.x1, w.x2)
      minZ = Math.min(minZ, w.z1, w.z2)
      maxZ = Math.max(maxZ, w.z1, w.z2)
      this.addWallSegment(
        w.x1,
        w.z1,
        w.x2,
        w.z2,
        this.numberOr(w.height_m, defaultHeight),
        this.numberOr(w.thickness_m, defaultThickness),
        wallMat
      )
    })
    const dx = maxX - minX
    const dz = maxZ - minZ
    if (Number.isFinite(dx) && Number.isFinite(dz) && dx > 0.05 && dz > 0.05) {
      const slab = new THREE.Mesh(
        new THREE.BoxGeometry(dx + 0.2, 0.06, dz + 0.2),
        new THREE.MeshStandardMaterial({ color: 0xeef3f9, roughness: 0.94, metalness: 0 })
      )
      slab.position.set((minX + maxX) / 2, -0.03, (minZ + maxZ) / 2)
      slab.receiveShadow = true
      slab.userData.shell = true
      this.shellGroup.add(slab)
    }
    return walls.length
  }

  private addWallSegment(ax: number, az: number, bx: number, bz: number, height: number, thickness: number, material: any): void {
    const THREE = this.T
    if (!THREE || !this.shellGroup) return
    const dx = bx - ax
    const dz = bz - az
    const len = Math.hypot(dx, dz)
    if (len < 0.01) return
    const mesh = new THREE.Mesh(new THREE.BoxGeometry(len, height, thickness), material)
    mesh.position.set((ax + bx) / 2, height / 2, (az + bz) / 2)
    mesh.rotation.y = -Math.atan2(dz, dx)
    mesh.castShadow = true
    mesh.receiveShadow = true
    mesh.userData.shell = true
    this.shellGroup.add(mesh)
  }

  private makeLabelSprite(text: string): any {
    const THREE = this.T
    if (!THREE || typeof document === 'undefined') return null
    const canvas = document.createElement('canvas')
    const dpr = 2
    canvas.width = 256 * dpr
    canvas.height = 64 * dpr
    const ctx = canvas.getContext('2d')
    if (!ctx) return null
    ctx.scale(dpr, dpr)
    ctx.clearRect(0, 0, 256, 64)
    ctx.fillStyle = 'rgba(255,255,255,0.88)'
    ctx.strokeStyle = 'rgba(71,101,147,0.26)'
    ctx.lineWidth = 2
    ctx.beginPath()
    if (typeof (ctx as any).roundRect === 'function') {
      ;(ctx as any).roundRect(3, 8, 250, 48, 14)
    } else {
      ctx.rect(3, 8, 250, 48)
    }
    ctx.fill()
    ctx.stroke()
    ctx.fillStyle = '#1f3a5f'
    ctx.font = '700 28px "PingFang SC", "Microsoft YaHei", sans-serif'
    ctx.textAlign = 'center'
    ctx.textBaseline = 'middle'
    ctx.fillText(text.length > 10 ? `${text.slice(0, 10)}…` : text, 128, 33)
    const texture = new THREE.CanvasTexture(canvas)
    texture.colorSpace = THREE.SRGBColorSpace
    texture.minFilter = THREE.LinearFilter
    const material = new THREE.SpriteMaterial({ map: texture, transparent: true, depthWrite: false, depthTest: false })
    const sprite = new THREE.Sprite(material)
    sprite.scale.set(3.3, 0.825, 1)
    sprite.renderOrder = 10
    return sprite
  }

  private validZoneBounds(zones: any): any[] {
    if (!Array.isArray(zones)) return []
    return zones
      .filter((zone) => {
        const b = zone?.bounds
        return (
          b &&
          ['x0', 'z0', 'x1', 'z1'].every((k) => typeof b[k] === 'number' && Number.isFinite(b[k])) &&
          b.x1 > b.x0 &&
          b.z1 > b.z0
        )
      })
      .map((zone) => ({ zone, x0: zone.bounds.x0, z0: zone.bounds.z0, x1: zone.bounds.x1, z1: zone.bounds.z1 }))
  }

  private numberOr(value: any, fallback: number): number {
    return typeof value === 'number' && Number.isFinite(value) && value > 0 ? value : fallback
  }

  private applyShellVisibility(): void {
    if (this.shellGroup) this.shellGroup.visible = this.shellVisible
  }

  private clearShell(): void {
    this.shellLoadSeq += 1
    if (!this.shellGroup) return
    this.shellGroup.children.slice().forEach((child: any) => {
      this.disposeObject(child)
      this.shellGroup.remove(child)
    })
    this.shellInfo = { source: 'none', wallCount: 0, zoneCount: 0 }
  }

  // ==================== 内部：模型 / 标记 ====================

  private async loadModel(node: StageNode, object: Space3dObject): Promise<void> {
    if (!object.assetRef) return
    this.glbRequested += 1
    this.emitStats()
    try {
      const raw: any = await this.assetFetcher(object.assetRef)
      if (this.disposed || !this.nodes.has(object.objectId)) return

      // 兼容 ArrayBuffer / Blob / TypedArray 三种返回形态，统一成 ArrayBuffer
      let buffer: ArrayBuffer
      if (raw instanceof ArrayBuffer) buffer = raw
      else if (raw instanceof Blob) buffer = await raw.arrayBuffer()
      else if (raw?.buffer instanceof ArrayBuffer) buffer = raw.buffer
      else throw new Error('资产响应不是有效的二进制数据')
      if (!buffer.byteLength) throw new Error('资产内容为空')

      const { GLTFLoader } = await import('three/examples/jsm/loaders/GLTFLoader.js')
      if (this.disposed) return
      const loader = new GLTFLoader()
      // 直接 parse 二进制 ArrayBuffer，不再经 Blob URL 二次请求，避免空内容解析
      await new Promise<void>((resolve, reject) => {
        loader.parse(
          buffer,
          '',
          (gltf: any) => {
            node.gltf = gltf
            node.modelHolder.add(gltf.scene)
            this.glbLoaded += 1
            this.frameCamera()
            this.emitStats()
            resolve()
          },
          (err: any) => reject(err)
        )
      })
    } catch (err: any) {
      // 单个模型失败不打断整包；标记占位保持在场景中
      this.buildMarker(node, object)
      const detail = err?.message || err?.type || '资源不可用'
      this.cb.onError?.(`模型「${object.name || object.objectId}」（${object.assetRef}）加载失败：${detail}`)
    }
  }

  private buildMarker(node: StageNode, object: Space3dObject): void {
    const THREE = this.T
    const color = MARKER_COLOR[object.objectType || 'physical'] || MARKER_COLOR.physical
    const isGroup = object.objectType === 'virtual_light_group'
    const radius = isGroup ? 0.09 : 0.055

    const sphere = new THREE.Mesh(
      new THREE.SphereGeometry(radius, 18, 14),
      new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 0.35, roughness: 0.5 })
    )
    const ring = new THREE.Mesh(
      new THREE.RingGeometry(radius * 1.5, radius * 1.9, 28),
      new THREE.MeshBasicMaterial({ color, transparent: true, opacity: 0.7, side: THREE.DoubleSide })
    )
    ring.rotation.x = -Math.PI / 2
    ring.position.y = 0.01
    node.markerHolder.add(sphere)
    node.markerHolder.add(ring)
  }

  private applyTransform(node: StageNode, transform?: Space3dTransform): void {
    const t = transform || {}
    // 以嵌套 anchor 为准；兼容扁平 anchorX/anchorY/anchorZ 旧字段
    const anchor = t.anchor || {
      x: (t as any).anchorX ?? 0,
      y: (t as any).anchorY ?? 0,
      z: (t as any).anchorZ ?? 0
    }
    node.group.position.set(anchor.x || 0, anchor.y || 0, anchor.z || 0)
    const rx = ((t.rotX ?? 0) * Math.PI) / 180
    const ry = (((t.rotY ?? t.rotYDeg ?? 0) as number) * Math.PI) / 180
    const rz = ((t.rotZ ?? 0) * Math.PI) / 180
    node.group.rotation.set(rx, ry, rz)
    node.group.scale.set(t.scaleX || 1, t.scaleY || 1, t.scaleZ || 1)
  }

  private applyHighlight(node: StageNode, active: boolean): void {
    node.group.traverse((child: any) => {
      if (child.isMesh && child.material?.emissive) {
        child.material.emissiveIntensity = active ? 0.65 : 0.35
      }
    })
  }

  // ==================== 拾取 / 相机 ====================

  /** 监听 WebGL 上下文丢失 / 恢复：丢失时必须 preventDefault 允许浏览器恢复，事件上抛给页面降级 */
  private bindContextEvents(canvas: HTMLCanvasElement): void {
    this.contextLostHandler = (e: Event) => {
      e.preventDefault()
      if (this.disposed) return
      this.contextLost = true
      this.cb.onFallback?.('lost', 'WebGL 渲染上下文已丢失')
    }
    this.contextRestoredHandler = (e: Event) => {
      e.preventDefault()
      if (this.disposed) return
      this.contextLost = false
      this.cb.onFallback?.('restored', 'WebGL 渲染上下文已恢复')
    }
    canvas.addEventListener('webglcontextlost', this.contextLostHandler)
    canvas.addEventListener('webglcontextrestored', this.contextRestoredHandler)
  }

  private bindPointer(canvas: HTMLElement): void {
    canvas.addEventListener('pointerdown', (e: PointerEvent) => {
      this.downX = e.clientX
      this.downY = e.clientY
    })
    canvas.addEventListener('pointerup', (e: PointerEvent) => {
      const moved = Math.hypot(e.clientX - this.downX, e.clientY - this.downY)
      if (moved > 5) return
      this.pick(e.clientX, e.clientY)
    })
  }

  private pick(clientX: number, clientY: number): void {
    if (!this.renderer || !this.camera) return
    const THREE = this.T
    const rect = this.renderer.domElement.getBoundingClientRect()
    const ndc = new THREE.Vector2(
      ((clientX - rect.left) / rect.width) * 2 - 1,
      -((clientY - rect.top) / rect.height) * 2 + 1
    )
    this.raycaster.setFromCamera(ndc, this.camera)
    const targets: any[] = []
    this.nodes.forEach((n) => {
      if (n.group.visible) targets.push(n.group)
    })
    const hits = this.raycaster.intersectObjects(targets, true)
    let objectId: string | null = null
    for (const hit of hits) {
      let cur: any = hit.object
      while (cur && !cur.userData?.objectId) cur = cur.parent
      if (cur?.userData?.objectId) {
        objectId = cur.userData.objectId
        break
      }
    }
    this.cb.onPick?.(objectId)
  }

  private focusNode(objectId: string): void {
    const node = this.nodes.get(objectId)
    if (!node || !this.controls || !this.camera) return
    const THREE = this.T
    const box = new THREE.Box3().setFromObject(node.group)
    if (box.isEmpty()) return
    const center = box.getCenter(new THREE.Vector3())
    const size = box.getSize(new THREE.Vector3())
    const maxDim = Math.max(size.x, size.y, size.z, 0.4)
    const dir = new THREE.Vector3().subVectors(this.camera.position, this.controls.target)
    if (dir.lengthSq() < 1e-6) dir.set(1, 0.75, 1)
    dir.normalize()
    const dist = Math.min(10, Math.max(2.0, maxDim * 4.5))
    this.controls.target.copy(center)
    this.camera.position.copy(center).addScaledVector(dir, dist)
    this.camera.updateProjectionMatrix()
  }

  private frameCamera(): void {
    if (!this.scene || !this.camera || !this.controls) return
    const THREE = this.T
    const box = new THREE.Box3()
    let has = false
    if (this.shellGroup && this.shellGroup.visible && this.shellGroup.children.length) {
      const shellBox = new THREE.Box3().setFromObject(this.shellGroup)
      if (!shellBox.isEmpty()) {
        box.union(shellBox)
        has = true
      }
    }
    this.nodes.forEach((n) => {
      if (!n.group.visible) return
      const b = new THREE.Box3().setFromObject(n.group)
      if (!b.isEmpty()) {
        box.union(b)
        has = true
      }
    })
    if (!has || box.isEmpty()) return
    const center = box.getCenter(new THREE.Vector3())
    const size = box.getSize(new THREE.Vector3())
    const maxDim = Math.max(size.x, size.y, size.z, 1)
    this.controls.target.copy(center)
    const dist = maxDim * 1.15
    this.camera.position.set(center.x + dist * 0.72, center.y + dist * 0.82, center.z + dist * 0.9)
    this.camera.lookAt(center)
    this.camera.updateProjectionMatrix()
  }

  // ==================== 事件循环 / 尺寸 ====================

  private loop = (): void => {
    if (this.disposed) return
    this.rafId = requestAnimationFrame(this.loop)
    // 上下文丢失期间停止提交帧，避免在失效 GL 上下文上持续绘制
    if (!this.webglAvailable || !this.renderer || this.contextLost) return
    this.controls?.update()
    this.renderer.render(this.scene, this.camera)
  }

  private scheduleResize(): void {
    clearTimeout(this.resizeTimer)
    this.resizeTimer = setTimeout(() => this.resize(), 60)
  }

  private resize(): void {
    if (!this.renderer || !this.camera || !this.host) return
    const w = this.host.clientWidth || 1
    const h = this.host.clientHeight || 1
    this.renderer.setSize(w, h, false)
    this.camera.aspect = w / h
    this.camera.updateProjectionMatrix()
  }

  // ==================== 资源释放 ====================

  private clearNodes(): void {
    if (!this.scene) return
    this.nodes.forEach((node) => {
      this.disposeObject(node.group)
      this.scene.remove(node.group)
    })
    this.nodes.clear()
    // 延迟释放 Blob URL，避免当前帧纹理仍被引用（v1.0.13 经验：1500ms）
    const urls = Array.from(this.urlCache.values())
    this.urlCache.clear()
    setTimeout(() => urls.forEach((u) => URL.revokeObjectURL(u)), 1500)
  }

  private disposeObject(root: any): void {
    root.traverse((child: any) => {
      if (child.geometry) child.geometry.dispose()
      if (child.material) {
        const materials = Array.isArray(child.material) ? child.material : [child.material]
        materials.forEach((m: any) => {
          Object.values(m).forEach((v: any) => {
            if (v && v.isTexture) v.dispose()
          })
          m.dispose()
        })
      }
    })
  }

  dispose(): void {
    this.disposed = true
    cancelAnimationFrame(this.rafId)
    clearTimeout(this.resizeTimer)
    this.observer?.disconnect()
    const canvas = this.renderer?.domElement as HTMLCanvasElement | null | undefined
    if (canvas && this.contextLostHandler) canvas.removeEventListener('webglcontextlost', this.contextLostHandler)
    if (canvas && this.contextRestoredHandler) canvas.removeEventListener('webglcontextrestored', this.contextRestoredHandler)
    this.contextLostHandler = null
    this.contextRestoredHandler = null
    this.clearNodes()
    this.clearShell()
    this.controls?.dispose()
    this.envRT?.dispose()
    this.pmrem?.dispose()
    this.renderer?.dispose()
    if (this.renderer?.domElement?.parentElement === this.host) {
      this.host.removeChild(this.renderer.domElement)
    }
    this.webglAvailable = true
    this.contextLost = false
    this.scene = null
    this.renderer = null
    this.camera = null
    this.controls = null
  }

  // ==================== 统计回调 ====================

  private emitStats(): void {
    this.cb.onStats?.({
      glbRequested: this.glbRequested,
      glbLoaded: this.glbLoaded,
      objectCount: this.nodes.size,
      shellSource: this.shellInfo.source,
      shellWallCount: this.shellInfo.wallCount,
      shellZoneCount: this.shellInfo.zoneCount
    })
  }
}
