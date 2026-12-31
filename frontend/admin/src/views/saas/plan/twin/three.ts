/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * three.js 依赖的懒加载入口
 *
 * 为什么不直接静态 import：
 *  - 与 Iso3DStage 一致，three 体积大，只有真正进入孪生视图才加载，不拖累首屏；
 *  - 项目未安装 @types/three，统一用 any 引用，避免类型声明缺失阻塞构建。
 */

export let THREE: any = null
export let GLTFLoader: any = null
export let GLTFExporter: any = null
export let RoomEnvironment: any = null
export let mergeGeometries: ((geos: any[]) => any) | null = null

let pending: Promise<void> | null = null

export const loadThreeKit = (): Promise<void> => {
  if (THREE) {
    return Promise.resolve()
  }
  if (!pending) {
    pending = Promise.all([
      import('three'),
      import('three/examples/jsm/loaders/GLTFLoader.js'),
      import('three/examples/jsm/exporters/GLTFExporter.js'),
      import('three/examples/jsm/environments/RoomEnvironment.js'),
      import('three/examples/jsm/utils/BufferGeometryUtils.js')
    ])
      .then(([threeMod, loaderMod, exporterMod, envMod, utilMod]) => {
        THREE = threeMod
        GLTFLoader = (loaderMod as any).GLTFLoader
        GLTFExporter = (exporterMod as any).GLTFExporter
        RoomEnvironment = (envMod as any).RoomEnvironment
        mergeGeometries = (utilMod as any).mergeGeometries
      })
      .catch((err) => {
        pending = null
        throw err
      })
  }
  return pending
}