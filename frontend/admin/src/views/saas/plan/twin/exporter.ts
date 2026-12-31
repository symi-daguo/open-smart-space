/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 程序化户型 → GLB 模型导出（three 自带 GLTFExporter，MIT，随 three 一起分发）
 *
 * 导出物：
 *  - scene.glb：纯色 PBR 材质、节点按 TwinManifest mesh_node 命名（Room_* / Device_* / Walls_*），
 *    体积小、无外部贴图，可被 Blender / three.js 直接打开二次加工；
 *  - twin.json：与 scene.glb 配套的 0.2.0 Manifest（scene.glb 指向同目录 scene.glb）。
 */
import { GLTFExporter } from './three'
import { buildPlanScene } from './geometry'
import type { BuildPlanSceneInput } from './internal'
import type { TwinManifest } from './types'

export async function exportGlbScene(input: BuildPlanSceneInput): Promise<{ glb: Blob; manifest: TwinManifest }> {
  const data = buildPlanScene({ ...input, exportMode: true })
  try {
    const exporter = new GLTFExporter()
    const result: any = await exporter.parseAsync(data.root, { binary: true, onlyVisible: true })
    const buffer: ArrayBuffer = result instanceof ArrayBuffer ? result : result?.buffer
    const manifest: TwinManifest = {
      ...input.manifest,
      scene: { ...input.manifest.scene, glb: 'scene.glb', unit: 'm', up_axis: 'Y', scale: 1 }
    }
    return { glb: new Blob([buffer], { type: 'model/gltf-binary' }), manifest }
  } finally {
    const materials = new Set<any>()
    data.root.traverse((obj: any) => {
      obj.geometry?.dispose?.()
      if (obj.material) {
        if (Array.isArray(obj.material)) obj.material.forEach((m: any) => materials.add(m))
        else materials.add(obj.material)
      }
    })
    data.extraDispose.forEach((fn) => fn())
    materials.forEach((m: any) => m?.dispose?.())
  }
}