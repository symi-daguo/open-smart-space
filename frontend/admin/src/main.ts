// 引入unocss css
import '@/plugins/unocss'
import { useBrandStoreWithOut } from '@/store/modules/brand'

// 导入全局的svg图标
import '@/plugins/svgIcon'

// 本地注册 iconify 图标集：断掉 api.iconify.design 外网依赖（内网部署必需）
// 图标 JSON 合计约 7.8MB，改用动态 import（见该文件注释），此处只引函数
import { setupIconify, setupIconifyForCustomer } from '@/plugins/iconify'

// 初始化多语言
import { setupI18n } from '@/plugins/vueI18n'

// 引入状态管理
import { setupStore } from '@/store'

// 全局组件
import { setupGlobCom } from '@/components'

// 引入 element-plus
import { setupElementPlus } from '@/plugins/elementPlus'

// 引入全局样式
import { PALETTE } from '@/styles/palette'
import '@/styles/index.scss'
import '@/styles/brand.css' // 品牌视觉覆盖：三区配色 + 靛蓝主色
import '@/styles/a11y-print.scss' // 可访问性 / 打印基础样式（减少动态、焦点轮廓、后台打印）

// 引入动画
import '@/plugins/animate.css'

// 路由
import router, { setupRouter } from '@/router'

// 指令
import { setupAuth, setupMountedFocus } from '@/directives'

import { createApp } from 'vue'

import App from './App.vue'

import './permission'

import '@/plugins/tongji' // 百度统计
import Logger from '@/utils/Logger'

import VueDOMPurifyHTML from 'vue-dompurify-html' // 解决v-html 的安全隐患

import print from 'vue3-print-nb' // 打印插件

// 处理 Vite 预加载模块失败（如重新构建后 chunk 哈希变化），自动刷新页面
window.addEventListener('vite:preloadError', (event) => {
  event.preventDefault()
  window.location.reload()
})

// 创建实例
const setupAll = async () => {
  const app = createApp(App)

  await setupI18n(app)

  /*
   * 图标集在 mount 前注册完，否则首屏会先渲染成无图标、再突然补齐。
   * 但必须加超时：图标是 11 个独立 chunk，弱网/丢包时任何一个挂住都会让 Promise 一直 pending，
   * 用户看到的就是永久白屏。5 秒没齐就先放行，缺的图标随后补（addCollection 是幂等的）。
   */
  /*
   * 客户演示页按路由分流：只加载 ep(31KB) + mdi 子集(61KB)。
   * 全量 12 套 ≈2.6MB gzip，在 8Mbps 出网下客户要多等 2 秒多，而该页只用 mdi/ep。
   */
  const customerViewer = /\/plan\/viewer/.test(location.pathname)
  await Promise.race([
    customerViewer ? setupIconifyForCustomer() : setupIconify(),
    new Promise<void>((resolve) => {
      setTimeout(() => {
        console.warn('[iconify] 图标集加载超时 5s，先放行首屏')
        resolve()
      }, 5000)
    })
  ])

  setupStore(app)

  setupGlobCom(app)

  // 设计 Token 调色板供模板表达式读取（如 :schema、:color 需要真实色值）
  app.config.globalProperties.$palette = PALETTE

  setupElementPlus(app)

  // form-create 改为在使用表单的页面按需安装（见 @/plugins/formCreate 的 useFormCreate），
  // 这里提前声明它全局 mixin 中的 formCreateInject 属性，避免已渲染过的组件将其透传为 DOM 属性
  // type: null、default: undefined 与原插件 props: ['formCreateInject'] 一致，接受任意类型
  app.mixin({ props: { formCreateInject: { type: null, default: undefined } } })

  setupRouter(app)

  // directives 指令
  setupAuth(app)
  setupMountedFocus(app)

  await router.isReady()

  // 品牌配置必须在 mount 之前加载完：
  // 页面的 useTitle() 在 setup 时就把 document.title 定下来了，
  // 若晚于 mount 再改标题，首屏会先闪一下 .env 里的兜底标题。
  // 接口失败也不阻塞启动（load 内部已静默降级到本地缓存 / .env 兜底）。
  await useBrandStoreWithOut().load()

  app.use(VueDOMPurifyHTML)

  // 打印
  app.use(print)

  app.mount('#app')
}

setupAll()

Logger.prettyPrimary(`欢迎使用`, useBrandStoreWithOut().config?.brandName || import.meta.env.VITE_APP_TITLE)
