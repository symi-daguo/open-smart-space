/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 设备标记与特效挂载（灯光光晕 / 空调气流 / 摄像头视锥 / 告警脉冲 / 窗帘 / 聚焦环）
 *
 * 每个点位一个 MarkerRig：程序化户型里它是完整的小型设备模型；
 * 导入 GLB 模型时（standalone），只把光晕/视锥/拾取球挂到模型节点包围盒中心。
 */
import { THREE } from './three'
import type { MarkerRig, TwinMaterialLib } from './internal'
import { resolveDeviceModel } from './deviceModels'

export interface MarkerRigOptions {
  node: any
  adapter: string
  system: string
  itemId: string | null
  x: number
  y?: number
  z: number
  pickRadius?: number
  lib: TwinMaterialLib
  extraDispose: Array<() => void>
  exportMode?: boolean
  exportMat?: any
  exportDark?: any
  /** GLB 模式：不生成主体，只生成特效与拾取球 */
  standalone?: boolean
  /** 设备造型（deviceModels.ts 目录 id；空则按适配器默认） */
  model?: string
}

export const createMarkerRig = (opts: MarkerRigOptions): MarkerRig => {
  const { node, adapter, system, itemId, x, z, lib, extraDispose, exportMode, standalone } = opts
  const y = opts.y || 0
  const model = resolveDeviceModel(adapter, opts.model)
  const group = new THREE.Group()
  group.name = node.mesh_node || node.id
  group.position.set(x, y, z)
  group.userData.twinNodeId = node.id
  group.userData.itemId = itemId
  group.userData.adapter = adapter

  const rig: MarkerRig = {
    nodeId: node.id,
    itemId,
    name: node.name,
    adapter,
    system,
    group,
    pick: null,
    pos: new THREE.Vector3(x, 0, z),
    core: null,
    center: new THREE.Vector3(x, y || 0.52, z),
    glowMat: null,
    halo: null,
    haloBaseSize: 0.6,
    ring: null,
    focusRing: null,
    alertRing: null,
    cone: null,
    airflow: null,
    curtain: null,
    fromGlb: Boolean(standalone),
    userVisible: true
  }

  if (exportMode) {
    // 导出 GLB：只保留可辨识的简化体块，便于外部工具按 mesh_node 绑定
    const mat = opts.exportMat || opts.exportDark
    let geo: any
    if (adapter === 'light') geo = new THREE.SphereGeometry(0.12, 12, 10)
    else if (adapter === 'camera') geo = new THREE.BoxGeometry(0.2, 0.13, 0.14)
    else if (adapter === 'cover') geo = new THREE.BoxGeometry(0.62, 0.1, 0.12)
    else if (adapter === 'climate') geo = new THREE.BoxGeometry(0.6, 0.22, 0.16)
    else if (adapter === 'sensor' || adapter === 'binary_sensor') geo = new THREE.CylinderGeometry(0.08, 0.08, 0.04, 16)
    else if (adapter === 'media_player') geo = new THREE.BoxGeometry(0.6, 0.36, 0.05)
    else geo = new THREE.BoxGeometry(0.16, 0.16, 0.05)
    const mesh = new THREE.Mesh(geo, mat)
    mesh.position.y = adapter === 'light' ? 0.55 : 0.52
    mesh.name = `${node.mesh_node}_mesh`
    group.add(mesh)
    rig.core = mesh
    extraDispose.push(() => geo.dispose?.())
    return rig
  }

  const pickRadius = Math.max(0.26, Number(node.pick_radius) || 0.3)
  const pickMat = new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false, colorWrite: false })
  extraDispose.push(() => pickMat.dispose?.())
  const pickGeo = new THREE.SphereGeometry(pickRadius, 12, 8)
  extraDispose.push(() => pickGeo.dispose?.())
  const pick = new THREE.Mesh(pickGeo, pickMat)
  pick.position.y = standalone ? 0 : 0.52
  pick.name = `${node.id}_pick`
  pick.userData.twinNodeId = node.id
  pick.renderOrder = -1
  group.add(pick)
  rig.pick = pick

  // 地面底环（所有点位都有，过滤时保留一个淡淡的小圆点）
  const ringGeo = new THREE.RingGeometry(0.235, 0.27, 26)
  extraDispose.push(() => ringGeo.dispose?.())
  const ring = new THREE.Mesh(ringGeo, lib.ringBase)
  ring.rotation.x = -Math.PI / 2
  ring.position.y = standalone ? 0.02 - y : 0.022
  ring.renderOrder = 1
  group.add(ring)
  rig.ring = ring

  const focusGeo = new THREE.RingGeometry(0.3, 0.345, 36)
  extraDispose.push(() => focusGeo.dispose?.())
  const focusRing = new THREE.Mesh(focusGeo, lib.ringFocus)
  focusRing.rotation.x = -Math.PI / 2
  focusRing.position.y = standalone ? 0.025 - y : 0.026
  focusRing.visible = false
  focusRing.renderOrder = 3
  group.add(focusRing)
  rig.focusRing = focusRing

  if (standalone) {
    // GLB：中心在包围盒中心，灯光光晕挂在中心高度；视锥 / 气流按中心向下/向前展开
    buildEffectsOnly(rig, opts, lib, extraDispose)
    return rig
  }

  const core = new THREE.Group()
  core.name = `${node.id}_core`
  group.add(core)
  rig.core = core

  if (adapter === 'light') {
    const glowMat = new THREE.MeshStandardMaterial({
      color: 0xfff3dd,
      emissive: 0xffd28a,
      emissiveIntensity: 0.5,
      roughness: 0.35,
      metalness: 0
    })
    extraDispose.push(() => glowMat.dispose?.())
    rig.glowMat = glowMat
    if (model === 'dome') {
      // 吸顶灯：贴顶圆盘 + 暗色外圈
      const capGeo = new THREE.CylinderGeometry(0.2, 0.2, 0.022, 26)
      extraDispose.push(() => capGeo.dispose?.())
      const cap = new THREE.Mesh(capGeo, lib.deviceDark)
      cap.position.y = 0.66
      core.add(cap)
      const discGeo = new THREE.CylinderGeometry(0.165, 0.15, 0.05, 24)
      extraDispose.push(() => discGeo.dispose?.())
      const disc = new THREE.Mesh(discGeo, glowMat)
      disc.position.y = 0.62
      core.add(disc)
      rig.center.set(x, 0.62, z)
      rig.haloBaseSize = 0.72
    } else if (model === 'strip') {
      // 线性灯带：横向灯条 + 金属吊杆
      const housingGeo = new THREE.BoxGeometry(0.92, 0.045, 0.115)
      extraDispose.push(() => housingGeo.dispose?.())
      const housing = new THREE.Mesh(housingGeo, lib.deviceDark)
      housing.position.y = 0.635
      core.add(housing)
      const barGeo = new THREE.BoxGeometry(0.86, 0.028, 0.075)
      extraDispose.push(() => barGeo.dispose?.())
      const bar = new THREE.Mesh(barGeo, glowMat)
      bar.position.y = 0.6
      core.add(bar)
      const rodGeo = new THREE.CylinderGeometry(0.008, 0.008, 0.2, 6)
      extraDispose.push(() => rodGeo.dispose?.())
      for (const dx of [-0.32, 0.32]) {
        const rod = new THREE.Mesh(rodGeo, lib.deviceDark)
        rod.position.set(dx, 0.74, 0)
        core.add(rod)
      }
      rig.center.set(x, 0.6, z)
      rig.haloBaseSize = 0.95
    } else if (model === 'spot') {
      // 嵌入式射灯：短杆 + 小口径灯头
      const stemGeo = new THREE.CylinderGeometry(0.014, 0.016, 0.16, 8)
      extraDispose.push(() => stemGeo.dispose?.())
      const stem = new THREE.Mesh(stemGeo, lib.deviceDark)
      stem.position.y = 0.36
      core.add(stem)
      const ringGeo = new THREE.CylinderGeometry(0.082, 0.082, 0.026, 18)
      extraDispose.push(() => ringGeo.dispose?.())
      const ring = new THREE.Mesh(ringGeo, lib.deviceDark)
      ring.position.y = 0.5
      core.add(ring)
      const bulbGeo = new THREE.CylinderGeometry(0.058, 0.066, 0.04, 18)
      extraDispose.push(() => bulbGeo.dispose?.())
      const bulb = new THREE.Mesh(bulbGeo, glowMat)
      bulb.position.y = 0.475
      core.add(bulb)
      rig.center.set(x, 0.49, z)
      rig.haloBaseSize = 0.5
    } else {
      // default pendant：吊球灯
      const stemGeo = new THREE.CylinderGeometry(0.018, 0.022, 0.42, 10)
      const stem = new THREE.Mesh(stemGeo, lib.deviceDark)
      stem.position.y = 0.21
      core.add(stem)
      extraDispose.push(() => stemGeo.dispose?.())
      const bulbGeo = new THREE.SphereGeometry(0.088, 18, 14)
      extraDispose.push(() => bulbGeo.dispose?.())
      const bulb = new THREE.Mesh(bulbGeo, glowMat)
      bulb.position.y = 0.5
      core.add(bulb)
      rig.center.set(x, 0.5, z)
    }
    addHalo(rig, lib, extraDispose)
  } else if (adapter === 'cover') {
    const rodGeo = new THREE.CylinderGeometry(0.016, 0.016, 0.82, 8)
    extraDispose.push(() => rodGeo.dispose?.())
    const rod = new THREE.Mesh(rodGeo, lib.deviceDark)
    rod.rotation.z = Math.PI / 2
    rod.position.y = 1.12
    core.add(rod)
    const curtainMat = new THREE.MeshStandardMaterial({
      map: lib.curtainMap,
      color: model === 'blind' ? 0xc8c2b4 : 0xa9bdd8,
      roughness: 0.92,
      metalness: 0,
      side: THREE.DoubleSide,
      transparent: true,
      opacity: 0.88
    })
    extraDispose.push(() => curtainMat.dispose?.())
    if (model === 'blind') {
      // 百叶帘：顶盒 + 多片竖向帘片，整体缩放模拟收拢
      const headGeo = new THREE.BoxGeometry(0.78, 0.06, 0.07)
      extraDispose.push(() => headGeo.dispose?.())
      const head = new THREE.Mesh(headGeo, lib.deviceDark)
      head.position.y = 1.09
      core.add(head)
      const group = new THREE.Group()
      group.position.x = -0.34
      const slatGeo = new THREE.PlaneGeometry(0.075, 0.96)
      extraDispose.push(() => slatGeo.dispose?.())
      for (let i = 0; i < 7; i++) {
        const slat = new THREE.Mesh(slatGeo, curtainMat)
        slat.position.set(i * 0.105 + 0.04, 0.58, 0)
        group.add(slat)
      }
      group.userData.fullWidth = 0.72
      core.add(group)
      rig.curtain = group
    } else {
      const curtainGeo = new THREE.PlaneGeometry(0.72, 1.04)
      extraDispose.push(() => curtainGeo.dispose?.())
      const curtain = new THREE.Mesh(curtainGeo, curtainMat)
      curtain.position.y = 0.58
      curtain.userData.fullWidth = 0.72
      core.add(curtain)
      rig.curtain = curtain
    }
  } else if (adapter === 'climate') {
    const glowMat = new THREE.MeshStandardMaterial({
      color: 0xdff3ff,
      emissive: 0x7fc8ff,
      emissiveIntensity: 0.3,
      roughness: 0.4,
      metalness: 0
    })
    extraDispose.push(() => glowMat.dispose?.())
    rig.glowMat = glowMat
    if (model === 'cassette') {
      // 嵌入式风管机：吊顶方形面板 + 四边风口
      const bodyGeo = new THREE.BoxGeometry(0.82, 0.075, 0.82)
      extraDispose.push(() => bodyGeo.dispose?.())
      const body = new THREE.Mesh(bodyGeo, lib.deviceBase)
      body.position.y = 0.64
      core.add(body)
      const panelGeo = new THREE.BoxGeometry(0.62, 0.02, 0.62)
      extraDispose.push(() => panelGeo.dispose?.())
      const panel = new THREE.Mesh(panelGeo, lib.deviceDark)
      panel.position.y = 0.595
      core.add(panel)
      const ventGeo = new THREE.BoxGeometry(0.56, 0.02, 0.045)
      extraDispose.push(() => ventGeo.dispose?.())
      for (const dz of [-0.26, 0, 0.26]) {
        const vent = new THREE.Mesh(ventGeo, lib.deviceDark)
        vent.position.set(0, 0.585, dz)
        core.add(vent)
      }
      const ledGeo = new THREE.BoxGeometry(0.09, 0.014, 0.03)
      extraDispose.push(() => ledGeo.dispose?.())
      const led = new THREE.Mesh(ledGeo, glowMat)
      led.position.set(0.26, 0.58, 0.26)
      core.add(led)
      rig.center.set(x, 0.6, z)
      buildAirflow(rig, lib, extraDispose, 0.58)
    } else {
      // 壁挂空调
      const bodyGeo = new THREE.BoxGeometry(0.66, 0.22, 0.16)
      extraDispose.push(() => bodyGeo.dispose?.())
      const body = new THREE.Mesh(bodyGeo, lib.deviceBase)
      body.position.y = 0.62
      core.add(body)
      const ventGeo = new THREE.BoxGeometry(0.52, 0.035, 0.02)
      extraDispose.push(() => ventGeo.dispose?.())
      const vent = new THREE.Mesh(ventGeo, lib.deviceDark)
      vent.position.set(0, 0.55, 0.085)
      core.add(vent)
      const ledGeo = new THREE.BoxGeometry(0.07, 0.016, 0.02)
      extraDispose.push(() => ledGeo.dispose?.())
      const led = new THREE.Mesh(ledGeo, glowMat)
      led.position.set(0.24, 0.66, 0.086)
      core.add(led)
      rig.center.set(x, 0.52, z)
      buildAirflow(rig, lib, extraDispose, 0.52)
    }
  } else if (adapter === 'camera') {
    const bodyGeo = new THREE.BoxGeometry(0.2, 0.11, 0.13)
    extraDispose.push(() => bodyGeo.dispose?.())
    const body = new THREE.Mesh(bodyGeo, lib.deviceBase)
    body.position.y = 0.58
    core.add(body)
    const lensGeo = new THREE.CylinderGeometry(0.032, 0.032, 0.05, 12)
    extraDispose.push(() => lensGeo.dispose?.())
    const lens = new THREE.Mesh(lensGeo, lib.deviceDark)
    lens.rotation.x = Math.PI / 2
    lens.position.set(0, 0.58, 0.075)
    core.add(lens)
    rig.center.set(x, 0.58, z)
    buildCone(rig, node, lib, extraDispose)
  } else if (adapter === 'binary_sensor') {
    const bodyGeo = new THREE.BoxGeometry(0.14, 0.14, 0.04)
    extraDispose.push(() => bodyGeo.dispose?.())
    const body = new THREE.Mesh(bodyGeo, lib.deviceBase)
    body.position.y = 0.5
    core.add(body)
    const dotGeo = new THREE.CircleGeometry(0.025, 12)
    extraDispose.push(() => dotGeo.dispose?.())
    const dot = new THREE.Mesh(dotGeo, lib.deviceDark)
    dot.position.set(0, 0.5, 0.022)
    core.add(dot)
    const alertGeo = new THREE.RingGeometry(0.24, 0.31, 30)
    extraDispose.push(() => alertGeo.dispose?.())
    const alertRing = new THREE.Mesh(alertGeo, lib.ringAlert)
    alertRing.rotation.x = -Math.PI / 2
    alertRing.position.y = 0.024
    alertRing.visible = false
    alertRing.renderOrder = 4
    group.add(alertRing)
    rig.alertRing = alertRing
  } else if (adapter === 'sensor') {
    const discGeo = new THREE.CylinderGeometry(0.075, 0.075, 0.035, 16)
    extraDispose.push(() => discGeo.dispose?.())
    const disc = new THREE.Mesh(discGeo, lib.deviceBase)
    disc.position.y = 0.5
    core.add(disc)
  } else if (adapter === 'media_player') {
    const screenGeo = new THREE.BoxGeometry(0.66, 0.38, 0.04)
    extraDispose.push(() => screenGeo.dispose?.())
    const screen = new THREE.Mesh(screenGeo, lib.deviceDark)
    screen.position.y = 0.62
    core.add(screen)
    rig.glowMat = makeStatusGlow(lib, extraDispose)
    const ledGeo = new THREE.BoxGeometry(0.08, 0.018, 0.02)
    extraDispose.push(() => ledGeo.dispose?.())
    const led = new THREE.Mesh(ledGeo, rig.glowMat)
    led.position.set(0, 0.4, 0.03)
    core.add(led)
  } else if (adapter === 'lock') {
    const lockGeo = new THREE.BoxGeometry(0.13, 0.17, 0.08)
    extraDispose.push(() => lockGeo.dispose?.())
    const lock = new THREE.Mesh(lockGeo, lib.deviceDark)
    lock.position.y = 0.5
    core.add(lock)
    rig.glowMat = makeStatusGlow(lib, extraDispose)
    const ledGeo = new THREE.SphereGeometry(0.018, 10, 8)
    extraDispose.push(() => ledGeo.dispose?.())
    const led = new THREE.Mesh(ledGeo, rig.glowMat)
    led.position.set(0, 0.54, 0.05)
    core.add(led)
  } else if (adapter === 'valve') {
    const bodyGeo = new THREE.CylinderGeometry(0.07, 0.07, 0.14, 12)
    extraDispose.push(() => bodyGeo.dispose?.())
    const body = new THREE.Mesh(bodyGeo, lib.deviceBase)
    body.position.y = 0.5
    core.add(body)
    const handleGeo = new THREE.BoxGeometry(0.18, 0.03, 0.05)
    extraDispose.push(() => handleGeo.dispose?.())
    const handle = new THREE.Mesh(handleGeo, lib.deviceDark)
    handle.position.y = 0.58
    core.add(handle)
    rig.glowMat = makeStatusGlow(lib, extraDispose)
    const ledGeo = new THREE.SphereGeometry(0.02, 10, 8)
    extraDispose.push(() => ledGeo.dispose?.())
    const led = new THREE.Mesh(ledGeo, rig.glowMat)
    led.position.set(0.08, 0.58, 0.02)
    core.add(led)
  } else {
    // switch / 控制面板 / 其他：小面板体块 + 状态指示灯
    const plateGeo = new THREE.BoxGeometry(0.17, 0.17, 0.04)
    extraDispose.push(() => plateGeo.dispose?.())
    const plate = new THREE.Mesh(plateGeo, lib.deviceBase)
    plate.position.y = 0.5
    core.add(plate)
    const keyGeo = new THREE.BoxGeometry(0.085, 0.085, 0.045)
    extraDispose.push(() => keyGeo.dispose?.())
    const key = new THREE.Mesh(keyGeo, lib.deviceDark)
    key.position.y = 0.5
    core.add(key)
    rig.glowMat = makeStatusGlow(lib, extraDispose)
    const ledGeo = new THREE.BoxGeometry(0.03, 0.012, 0.012)
    extraDispose.push(() => ledGeo.dispose?.())
    const led = new THREE.Mesh(ledGeo, rig.glowMat)
    led.position.set(0.055, 0.56, 0.024)
    core.add(led)
  }

  return rig
}

/** 开关/门锁/阀门/影音/空调的状态指示灯材质（随开/关状态亮灭） */
const makeStatusGlow = (lib: TwinMaterialLib, extraDispose: Array<() => void>) => {
  const mat = new THREE.MeshStandardMaterial({
    color: 0xd9efff,
    emissive: 0x5bb8ff,
    emissiveIntensity: 0.08,
    roughness: 0.35,
    metalness: 0
  })
  extraDispose.push(() => mat.dispose?.())
  return mat
}

/** 只有光晕 / 视锥 / 气流（GLB 模型节点） */
const buildEffectsOnly = (
  rig: MarkerRig,
  opts: MarkerRigOptions,
  lib: TwinMaterialLib,
  extraDispose: Array<() => void>
) => {
  const { adapter, node } = opts
  const localY = 0
  if (adapter === 'light') {
    const glowMat = new THREE.MeshStandardMaterial({
      color: 0xfff3dd,
      emissive: 0xffd28a,
      emissiveIntensity: 0.6,
      roughness: 0.35
    })
    extraDispose.push(() => glowMat.dispose?.())
    rig.glowMat = glowMat
    addHalo(rig, lib, extraDispose)
    // 保持 rig.center 为包围盒中心
  } else if (adapter === 'climate') {
    buildAirflow(rig, lib, extraDispose, localY - 0.05)
  } else if (adapter === 'camera') {
    buildCone(rig, node, lib, extraDispose)
  } else if (adapter === 'binary_sensor') {
    const alertGeo = new THREE.RingGeometry(0.24, 0.31, 30)
    extraDispose.push(() => alertGeo.dispose?.())
    const alertRing = new THREE.Mesh(alertGeo, lib.ringAlert)
    alertRing.rotation.x = -Math.PI / 2
    alertRing.position.y = 0.03 - rig.center.y + 0.02
    alertRing.visible = false
    alertRing.renderOrder = 4
    rig.group.add(alertRing)
    rig.alertRing = alertRing
  }
}

const addHalo = (rig: MarkerRig, lib: TwinMaterialLib, extraDispose: Array<() => void>) => {
  const mat = new THREE.SpriteMaterial({
    map: lib.haloMap,
    color: 0xffe2a8,
    transparent: true,
    opacity: 0,
    depthTest: false,
    depthWrite: false,
    blending: THREE.AdditiveBlending
  })
  extraDispose.push(() => mat.dispose?.())
  const sprite = new THREE.Sprite(mat)
  sprite.renderOrder = 14
  sprite.scale.setScalar(rig.haloBaseSize)
  // 相对于 group 的局部坐标
  sprite.position.set(0, rig.center.y - rig.group.position.y, 0)
  rig.group.add(sprite)
  rig.halo = sprite
}

const buildAirflow = (rig: MarkerRig, lib: TwinMaterialLib, extraDispose: Array<() => void>, relY: number) => {
  const mat = new THREE.MeshBasicMaterial({
    map: lib.airflowMap,
    color: 0x9ed8ff,
    transparent: true,
    opacity: 0.5,
    depthWrite: false,
    side: THREE.DoubleSide,
    blending: THREE.AdditiveBlending
  })
  extraDispose.push(() => mat.dispose?.())
  const group = new THREE.Group()
  group.position.set(0, relY, 0.06)
  const planes: any[] = []
  for (let i = 0; i < 5; i++) {
    const geo = new THREE.PlaneGeometry(0.11, 0.62)
    extraDispose.push(() => geo.dispose?.())
    const mesh = new THREE.Mesh(geo, mat)
    mesh.position.set(-0.24 + i * 0.12, -0.28, 0.02)
    mesh.rotation.y = (i - 2) * 0.12
    mesh.rotation.x = -0.22
    mesh.userData.baseY = -0.28
    mesh.userData.phase = i * 0.19
    group.add(mesh)
    planes.push(mesh)
  }
  group.visible = false
  rig.group.add(group)
  rig.airflow = { group, planes, mat }
}

const buildCone = (rig: MarkerRig, node: any, lib: TwinMaterialLib, extraDispose: Array<() => void>) => {
  const len = Math.max(1.6, Math.min(6, Number(node?.pick_radius) ? 3.4 : 3.4))
  const fov = (58 * Math.PI) / 180
  const radius = Math.tan(fov / 2) * len
  const geo = new THREE.ConeGeometry(radius, len, 26, 1, true)
  geo.translate(0, -len / 2, 0)
  geo.rotateX(-Math.PI / 2)
  extraDispose.push(() => geo.dispose?.())
  const mat = new THREE.MeshBasicMaterial({
    color: 0x4dd7ff,
    transparent: true,
    opacity: 0.14,
    side: THREE.DoubleSide,
    depthWrite: false,
    blending: THREE.AdditiveBlending
  })
  extraDispose.push(() => mat.dispose?.())
  const cone = new THREE.Mesh(geo, mat)
  cone.position.y = 0.58 - rig.group.position.y
  cone.rotation.y = -0.55
  cone.visible = false
  cone.renderOrder = 5
  rig.group.add(cone)
  rig.cone = cone
}