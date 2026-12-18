/**
 * 本地注册 iconify 图标集
 *
 * <p><b>为什么必须做</b>：`@iconify/vue` 遇到没注册的图标会去 `api.iconify.design` 拉 SVG。
 * 门店展厅多为内网部署，外网不通时图标全丢、控制台一片红 ——
 * 实测在本地就报 `https://api.iconify.design/zmdi.json ... 网络失败`。
 * 把用到的集合打进产物，就能彻底断掉这个外部依赖。
 *
 * <p><b>为什么只注册这些</b>：`@iconify/json` 是全量图标库，13 种前缀合计约 30MB。
 * 其中 `fluent`(12M) / `ph`(4.4M) / `ic`(4.3M) 只在「选图标」的弹窗里供人浏览，
 * 业务页面不渲染它们，打进来会让首包白白多 20MB。
 *
 * <p><b>为什么改成异步 import（2026-11-18）</b>：这 12 套 JSON 合计约 11.2MiB
 * （mdi 3.3M / tabler 2.1M / ion 1.4M / bi 1.1M / icon-park 1.1M / 其余零散），原来静态 import 全被压进
 * `vendor-initial`，主包因此到 12MB，首屏要白等近 5 秒解析。
 * 改成动态 import 后它们成为独立 chunk，可与主包并行下载、单独缓存，
 * 主包显著变小；`main.ts` 在 mount 前 await 本函数，确保图标先就绪再渲染，
 * 不会出现「先没图标再补齐」的闪烁。
 *
 * <p>新增图标集时：确认业务页面真的会渲染，再往下面的 loader 列表里加一行，
 * 并重新评估体积；只在选择器里露脸的集合不要加。
 */
import { addCollection } from '@iconify/vue'

/**
 * 按需加载并注册图标集。
 *
 * <p>失败不阻塞启动：任何一套加载失败只影响对应图标显示，不能让整站白屏。
 * 这些 chunk 与主包同源，内网环境不会走外网。
 */
export async function setupIconify(): Promise<void> {
  const loaders: Array<[string, () => Promise<any>]> = [
    // Element Plus 图标（项目里用得最多，约 2500 处）
    ['ep', () => import('@iconify/json/json/ep.json')],
    // 方案/设备点位图标
    ['mdi', () => import('@iconify/json/json/mdi.json')],
    // 骨架自带的部分图标
    ['zmdi', () => import('@iconify/json/json/zmdi.json')],
    ['ion', () => import('@iconify/json/json/ion.json')],
    // 业务里零散引用的几套
    ['ant-design', () => import('@iconify/json/json/ant-design.json')],
    ['fa', () => import('@iconify/json/json/fa.json')],
    ['fa-solid', () => import('@iconify/json/json/fa-solid.json')],
    ['tabler', () => import('@iconify/json/json/tabler.json')],
    ['bi', () => import('@iconify/json/json/bi.json')],
    ['vaadin', () => import('@iconify/json/json/vaadin.json')],
    ['system-uicons', () => import('@iconify/json/json/system-uicons.json')],
    ['icon-park-twotone', () => import('@iconify/json/json/icon-park-twotone.json')]
  ]

  const results = await Promise.allSettled(loaders.map(([, load]) => load()))
  const failed: string[] = []
  let registered = 0

  results.forEach((res, i) => {
    const name = loaders[i][0]
    if (res.status === 'fulfilled') {
      // JSON 的宽松类型与 addCollection 的 IconifyJSON 对不上，这里断言即可：
      // 数据来自官方包，结构一定正确
      addCollection((res.value?.default ?? res.value) as any)
      registered += 1
    } else {
      failed.push(name)
    }
  })

  if (failed.length) {
    console.warn(`[iconify] ${failed.length} 个图标集加载失败：${failed.join(', ')}（对应图标将缺失）`)
  }
  if (import.meta.env.DEV) {
    console.log(`[iconify] 已本地注册 ${registered} 个图标集`)
  }
}

/**
 * 客户演示页专用：只注册 `ep` + `mdi` 裁剪子集。
 *
 * <p><b>为什么不加载全部 12 套</b>：客户页 `/plan/viewer` 实测只渲染 `mdi`(30 个) 与 `ep`(6 个)
 * 两种前缀，而全量 12 套合计约 **2.6MB gzip**（mdi 3.3M / tabler 2.1M / ion 1.4M / bi 1.1M …）。
 * 2026-11-19 压测实测：客户首屏总传输 5.2MB 里有 2.2MB 是图标集，
 * 在 8Mbps 出网下等于白等 2.2 秒。管理端仍需全部图标，故按路由分流而非一刀切删除。
 *
 * <p>`ep` 全量只有 31KB(gzip)，直接给；`mdi` 只给裁剪后的 207 个（61KB），
 * 见 `assets/iconify/mdi-subset.json` 与 `designer/iconifyOffline.ts`。
 * 若客户页新增了子集外的图标，会显示空白而不是拉 3.3MB —— 这是刻意的取舍，
 * 补法：把该图标名加进子集（`scripts/gen-iconify-subset.mjs`）。
 */
export async function setupIconifyForCustomer(): Promise<void> {
  const tasks: Array<Promise<any>> = [
    import('@iconify/json/json/ep.json')
      .then((m: any) => addCollection((m?.default ?? m) as any))
      .catch(() => undefined)
  ]
  // mdi 子集是同步 addCollection，不需要 await
  const { ensurePlanIcons } = await import('@/views/saas/plan/designer/iconifyOffline')
  ensurePlanIcons()
  await Promise.allSettled(tasks)
}
