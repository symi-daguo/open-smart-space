/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 程序化 PBR 材质库（全部自绘，无任何外部贴图 / 付费素材）
 *
 * 视觉思路参考常见的程序化 PBR 渲染方案（程序化免费材质 + 柔和环境光 + 阴影），
 * 实现完全重写：
 *  - 用固定随机种子在 Canvas 上生成木地板 / 瓷砖 / 光晕 / 气流贴图，结果稳定可复现；
 *  - 贴图只生成 256px，内存占用小；
 *  - 统一在这里登记，dispose 时一次性释放，避免 WebGL 资源泄漏。
 */
import type { TwinMaterialLib } from './internal'
import { THREE } from './three'

/** 确定性 PRNG（mulberry32），同一个户型每次打开纹理一致 */
const prng = (seed: number) => {
  let a = seed >>> 0
  return () => {
    a = (a + 0x6d2b79f5) >>> 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

const makeCanvas = (w: number, h: number, draw: (ctx: CanvasRenderingContext2D) => void) => {
  const c = document.createElement('canvas')
  c.width = w
  c.height = h
  const ctx = c.getContext('2d')!
  draw(ctx)
  return c
}

const canvasTexture = (canvas: HTMLCanvasElement, repeat = false): any => {
  const tex = new THREE.CanvasTexture(canvas)
  tex.colorSpace = THREE.SRGBColorSpace
  if (repeat) {
    tex.wrapS = THREE.RepeatWrapping
    tex.wrapT = THREE.RepeatWrapping
  }
  tex.anisotropy = 4
  tex.needsUpdate = true
  return tex
}

/** 木地板：浅橡木长条板（1 张图 = 1.2m × 1.2m） */
const woodFloorCanvas = () =>
  makeCanvas(256, 256, (ctx) => {
    const rnd = prng(20261218)
    const planks = 8
    const ph = 256 / planks
    for (let i = 0; i < planks; i++) {
      const base = 205 + Math.floor(rnd() * 18)
      ctx.fillStyle = `rgb(${base}, ${base - 22}, ${base - 54})`
      ctx.fillRect(0, i * ph, 256, ph)
      // 木纹：若干条横向细线
      for (let k = 0; k < 7; k++) {
        const y = i * ph + 3 + rnd() * (ph - 6)
        ctx.strokeStyle = `rgba(120, 88, 52, ${0.05 + rnd() * 0.08})`
        ctx.lineWidth = 1
        ctx.beginPath()
        ctx.moveTo(0, y)
        ctx.bezierCurveTo(80, y + rnd() * 2 - 1, 170, y - rnd() * 2 + 1, 256, y)
        ctx.stroke()
      }
      // 板缝
      ctx.fillStyle = 'rgba(92, 66, 40, 0.28)'
      ctx.fillRect(0, i * ph, 256, 1)
      const seamX = Math.floor(rnd() * 256)
      ctx.fillRect(seamX, i * ph, 1, ph)
    }
  })

/** 瓷砖：600mm 方砖，1 张图 = 1.2m（2×2 块） */
const tileFloorCanvas = () =>
  makeCanvas(256, 256, (ctx) => {
    const rnd = prng(77)
    for (let y = 0; y < 2; y++) {
      for (let x = 0; x < 2; x++) {
        const v = 214 + Math.floor(rnd() * 10)
        ctx.fillStyle = `rgb(${v}, ${v - 2}, ${v - 6})`
        ctx.fillRect(x * 128, y * 128, 128, 128)
        // 轻微石纹
        for (let k = 0; k < 4; k++) {
          ctx.strokeStyle = `rgba(150, 150, 144, ${0.05 + rnd() * 0.05})`
          ctx.lineWidth = 1
          ctx.beginPath()
          const sx = x * 128 + rnd() * 128
          const sy = y * 128 + rnd() * 128
          ctx.moveTo(sx, sy)
          ctx.lineTo(sx + (rnd() - 0.5) * 60, sy + (rnd() - 0.5) * 60)
          ctx.stroke()
        }
      }
    }
    ctx.strokeStyle = 'rgba(150, 148, 140, 0.55)'
    ctx.lineWidth = 2
    for (const p of [0, 128, 256]) {
      ctx.beginPath()
      ctx.moveTo(0, p)
      ctx.lineTo(256, p)
      ctx.stroke()
      ctx.beginPath()
      ctx.moveTo(p, 0)
      ctx.lineTo(p, 256)
      ctx.stroke()
    }
  })

/** 柔和径向光晕（灯光 halo / 地面光斑） */
const haloCanvas = () =>
  makeCanvas(128, 128, (ctx) => {
    const g = ctx.createRadialGradient(64, 64, 2, 64, 64, 64)
    g.addColorStop(0, 'rgba(255,255,255,1)')
    g.addColorStop(0.28, 'rgba(255,255,255,0.55)')
    g.addColorStop(0.65, 'rgba(255,255,255,0.14)')
    g.addColorStop(1, 'rgba(255,255,255,0)')
    ctx.fillStyle = g
    ctx.fillRect(0, 0, 128, 128)
  })

/** 竖向单向气流渐变（空调气流面片） */
const airflowCanvas = () =>
  makeCanvas(32, 128, (ctx) => {
    const g = ctx.createLinearGradient(0, 0, 0, 128)
    g.addColorStop(0, 'rgba(255,255,255,0.85)')
    g.addColorStop(0.55, 'rgba(255,255,255,0.35)')
    g.addColorStop(1, 'rgba(255,255,255,0)')
    ctx.fillStyle = g
    ctx.fillRect(0, 0, 32, 128)
    const edge = ctx.createLinearGradient(0, 0, 32, 0)
    edge.addColorStop(0, 'rgba(0,0,0,0)')
    edge.addColorStop(0.5, 'rgba(255,255,255,0.6)')
    edge.addColorStop(1, 'rgba(0,0,0,0)')
    ctx.globalCompositeOperation = 'destination-in'
    ctx.fillStyle = edge
    ctx.fillRect(0, 0, 32, 128)
  })

/** 窗帘竖纹 */
const curtainCanvas = () =>
  makeCanvas(64, 64, (ctx) => {
    for (let x = 0; x < 64; x += 8) {
      ctx.fillStyle = 'rgba(255,255,255,0.22)'
      ctx.fillRect(x, 0, 4, 64)
      ctx.fillStyle = 'rgba(60,80,110,0.16)'
      ctx.fillRect(x + 4, 0, 4, 64)
    }
  })


/** 办公地毯：灰蓝色方块地毯 500mm 拼块 + 细密织纹 */
const carpetFloorCanvas = () =>
  makeCanvas(256, 256, (ctx) => {
    const rnd = prng(4096)
    for (let y = 0; y < 2; y++) {
      for (let x = 0; x < 2; x++) {
        const base = 172 + Math.floor(rnd() * 12)
        ctx.fillStyle = `rgb(${base}, ${base + 4}, ${base + 10})`
        ctx.fillRect(x * 128, y * 128, 128, 128)
        for (let k = 0; k < 160; k++) {
          ctx.fillStyle = `rgba(${rnd() > 0.5 ? 255 : 70}, ${rnd() > 0.5 ? 255 : 80}, ${rnd() > 0.5 ? 255 : 95}, 0.06)`
          ctx.fillRect(x * 128 + rnd() * 128, y * 128 + rnd() * 128, 2, 2)
        }
      }
    }
    ctx.strokeStyle = 'rgba(110, 120, 135, 0.35)'
    ctx.lineWidth = 1
    for (const p of [0, 128, 255]) {
      ctx.beginPath()
      ctx.moveTo(0, p)
      ctx.lineTo(256, p)
      ctx.stroke()
      ctx.beginPath()
      ctx.moveTo(p, 0)
      ctx.lineTo(p, 256)
      ctx.stroke()
    }
  })

/** 墙面哑光乳胶漆：极轻颗粒，避免大面积纯色死板 */
const wallPaintCanvas = () =>
  makeCanvas(128, 128, (ctx) => {
    const rnd = prng(881)
    ctx.fillStyle = '#f5f3ee'
    ctx.fillRect(0, 0, 128, 128)
    for (let i = 0; i < 520; i++) {
      const v = 238 + Math.floor(rnd() * 14)
      ctx.fillStyle = `rgba(${v}, ${v - 2}, ${v - 7}, 0.18)`
      ctx.fillRect(rnd() * 128, rnd() * 128, 1.5, 1.5)
    }
  })

/** 中央空调风管气流指示：流动虚线 + 箭头 */
const flowCanvas = () =>
  makeCanvas(64, 16, (ctx) => {
    ctx.clearRect(0, 0, 64, 16)
    ctx.fillStyle = 'rgba(255,255,255,0.9)'
    for (let x = 0; x < 64; x += 32) {
      ctx.beginPath()
      ctx.moveTo(x + 4, 8)
      ctx.lineTo(x + 16, 2)
      ctx.lineTo(x + 16, 6)
      ctx.lineTo(x + 26, 6)
      ctx.lineTo(x + 26, 10)
      ctx.lineTo(x + 16, 10)
      ctx.lineTo(x + 16, 14)
      ctx.closePath()
      ctx.fill()
    }
  })

export const buildTwinMaterials = (): TwinMaterialLib => {
  const textures: any[] = []
  const materials: any[] = []

  const woodTex = canvasTexture(woodFloorCanvas(), true)
  // ShapeGeometry 的 UV 单位是米：1.2 米铺一张图
  woodTex.repeat.set(1 / 1.2, 1 / 1.2)
  textures.push(woodTex)

  const tileTex = canvasTexture(tileFloorCanvas(), true)
  tileTex.repeat.set(1 / 1.2, 1 / 1.2)
  textures.push(tileTex)

  const haloMap = canvasTexture(haloCanvas(), false)
  textures.push(haloMap)

  const airflowMap = canvasTexture(airflowCanvas(), false)
  textures.push(airflowMap)

  const curtainMap = canvasTexture(curtainCanvas(), true)
  curtainMap.repeat.set(3, 2)
  textures.push(curtainMap)

  const carpetTex = canvasTexture(carpetFloorCanvas(), true)
  carpetTex.repeat.set(1, 1)
  textures.push(carpetTex)

  const wallTex = canvasTexture(wallPaintCanvas(), true)
  wallTex.repeat.set(2, 2)
  textures.push(wallTex)

  const flowMap = canvasTexture(flowCanvas(), true)
  flowMap.repeat.set(1, 1)
  flowMap.wrapS = THREE.RepeatWrapping
  flowMap.wrapT = THREE.ClampToEdgeWrapping
  textures.push(flowMap)

  const mk = (m: any) => {
    materials.push(m)
    return m
  }

  const floorWood = mk(new THREE.MeshStandardMaterial({ map: woodTex, color: 0xffffff, roughness: 0.72, metalness: 0.02 }))
  const floorTile = mk(new THREE.MeshStandardMaterial({ map: tileTex, color: 0xffffff, roughness: 0.42, metalness: 0.02 }))
  const floorCarpet = mk(new THREE.MeshStandardMaterial({ map: carpetTex, color: 0xffffff, roughness: 0.96, metalness: 0 }))
  const slab = mk(new THREE.MeshStandardMaterial({ color: 0xf1efe9, roughness: 0.95, metalness: 0 }))
  const wall = mk(new THREE.MeshStandardMaterial({ map: wallTex, color: 0xffffff, roughness: 0.94, metalness: 0 }))
  const wallAccent = mk(new THREE.MeshStandardMaterial({ color: 0xe6e1d7, roughness: 0.9, metalness: 0 }))
  const wallCap = mk(new THREE.MeshStandardMaterial({ color: 0xfdfcf9, roughness: 0.9, metalness: 0 }))
  const skirting = mk(new THREE.MeshStandardMaterial({ color: 0xd9dde4, roughness: 0.62, metalness: 0.02 }))
  const ceilingPad = mk(new THREE.MeshStandardMaterial({ color: 0xf3f5f8, roughness: 0.88, metalness: 0 }))
  const duct = mk(new THREE.MeshStandardMaterial({ color: 0xc9d1db, roughness: 0.38, metalness: 0.55 }))
  const ductInsulated = mk(new THREE.MeshStandardMaterial({ color: 0xe9edf2, roughness: 0.82, metalness: 0.05 }))
  const pipeBlue = mk(new THREE.MeshStandardMaterial({ color: 0x3f8fe8, roughness: 0.34, metalness: 0.42 }))
  const pipeOrange = mk(new THREE.MeshStandardMaterial({ color: 0xf29a4a, roughness: 0.36, metalness: 0.36 }))
  const pipeRed = mk(new THREE.MeshStandardMaterial({ color: 0xd9534f, roughness: 0.42, metalness: 0.28 }))
  const cableTray = mk(new THREE.MeshStandardMaterial({ color: 0x7b8492, roughness: 0.55, metalness: 0.5 }))
  const lightPanel = mk(
    new THREE.MeshStandardMaterial({ color: 0xfff8e8, emissive: 0xffe2ac, emissiveIntensity: 0.65, roughness: 0.42, metalness: 0 })
  )
  const ventDark = mk(new THREE.MeshStandardMaterial({ color: 0x2f3540, roughness: 0.55, metalness: 0.25 }))
  const ceilingFlow = mk(
    new THREE.MeshBasicMaterial({
      map: flowMap,
      color: 0x6fd2ff,
      transparent: true,
      opacity: 0,
      depthWrite: false,
      blending: THREE.AdditiveBlending,
      side: THREE.DoubleSide
    })
  )
  const office: Record<string, any> = {
    carcass: mk(new THREE.MeshStandardMaterial({ color: 0xe3e1dc, roughness: 0.55, metalness: 0.02 })),
    surface: mk(new THREE.MeshStandardMaterial({ color: 0xbda184, roughness: 0.52, metalness: 0.02 })),
    dark: mk(new THREE.MeshStandardMaterial({ color: 0x3b3f47, roughness: 0.55, metalness: 0.08 })),
    metal: mk(new THREE.MeshStandardMaterial({ color: 0xb7bcc4, roughness: 0.36, metalness: 0.78 })),
    soft: mk(new THREE.MeshStandardMaterial({ color: 0x7d8798, roughness: 0.93, metalness: 0 })),
    accent: mk(new THREE.MeshStandardMaterial({ color: 0xd9784a, roughness: 0.7, metalness: 0 })),
    glass: mk(
      new THREE.MeshStandardMaterial({
        color: 0xb7d8e8,
        roughness: 0.08,
        metalness: 0.1,
        transparent: true,
        opacity: 0.32,
        side: THREE.DoubleSide,
        depthWrite: false
      })
    )
  }
  const serverBody = mk(new THREE.MeshStandardMaterial({ color: 0x232a35, roughness: 0.42, metalness: 0.35 }))
  const serverPanel = mk(new THREE.MeshStandardMaterial({ color: 0x4a5464, roughness: 0.38, metalness: 0.55 }))
  const ledBlue = mk(new THREE.MeshBasicMaterial({ color: 0x4dd7ff }))
  const ledGreen = mk(new THREE.MeshBasicMaterial({ color: 0x4ade80 }))

  // 家具：按粗糙档合并 + 顶点色（与项目既有 3D 同样的 draw call 策略）
  const furnSoft = mk(new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.92, metalness: 0 }))
  const furnSemi = mk(new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.66, metalness: 0.02 }))
  const furnHard = mk(new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.34, metalness: 0.08 }))
  const furnGlass = mk(
    new THREE.MeshStandardMaterial({
      vertexColors: true,
      roughness: 0.06,
      metalness: 0.05,
      transparent: true,
      opacity: 0.28,
      side: THREE.DoubleSide,
      depthWrite: false
    })
  )
  const furnMetal = mk(new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.3, metalness: 0.65 }))

  const glass = mk(
    new THREE.MeshStandardMaterial({
      color: 0xbfe3ff,
      roughness: 0.04,
      metalness: 0,
      transparent: true,
      opacity: 0.26,
      side: THREE.DoubleSide,
      depthWrite: false
    })
  )
  const doorWood = mk(new THREE.MeshStandardMaterial({ color: 0xb68d61, roughness: 0.62, metalness: 0 }))
  const frameDark = mk(new THREE.MeshStandardMaterial({ color: 0x5e6672, roughness: 0.55, metalness: 0.2 }))

  const deviceBase = mk(new THREE.MeshStandardMaterial({ color: 0xf7f8fb, roughness: 0.45, metalness: 0.05 }))
  const deviceDark = mk(new THREE.MeshStandardMaterial({ color: 0x39404d, roughness: 0.5, metalness: 0.15 }))
  const ringBase = mk(
    new THREE.MeshBasicMaterial({ color: 0x8a97ab, transparent: true, opacity: 0.35, depthWrite: false })
  )
  const ringFocus = mk(
    new THREE.MeshBasicMaterial({ color: 0x2f7cf6, transparent: true, opacity: 0.95, depthWrite: false })
  )
  const ringAlert = mk(
    new THREE.MeshBasicMaterial({ color: 0xf06a6a, transparent: true, opacity: 0.9, depthWrite: false })
  )
  const rugMat = mk(new THREE.MeshStandardMaterial({ color: 0xc9d2e0, roughness: 0.98, metalness: 0 }))

  const shadowMat = mk(new THREE.ShadowMaterial({ opacity: 0.16 }))

  return {
    textures,
    materials,
    woodTex,
    tileTex,
    haloMap,
    airflowMap,
    curtainMap,
    floorWood,
    floorTile,
    floorCarpet,
    slab,
    wall,
    wallAccent,
    wallCap,
    skirting,
    ceilingPad,
    duct,
    ductInsulated,
    pipeBlue,
    pipeOrange,
    pipeRed,
    cableTray,
    lightPanel,
    ventDark,
    flowMap,
    ceilingFlow,
    office,
    serverBody,
    serverPanel,
    ledBlue,
    ledGreen,
    furnSoft,
    furnSemi,
    furnHard,
    furnGlass,
    furnMetal,
    glass,
    doorWood,
    frameDark,
    deviceBase,
    deviceDark,
    ringBase,
    ringFocus,
    ringAlert,
    rugMat,
    shadowMat,
    dispose() {
      for (const t of textures) t.dispose?.()
      for (const m of materials) m.dispose?.()
      textures.length = 0
      materials.length = 0
    }
  }
}