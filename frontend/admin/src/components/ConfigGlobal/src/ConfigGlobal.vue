<script setup lang="ts">
import { provide, computed, watch, onMounted } from 'vue'
import { propTypes } from '@/utils/propTypes'
import { ComponentSize, ElConfigProvider } from 'element-plus'
import { useLocaleStore } from '@/store/modules/locale'
import { useWindowSize } from '@vueuse/core'
import { useAppStore } from '@/store/modules/app'
import { setCssVar } from '@/utils'
import { useDesign } from '@/hooks/web/useDesign'
import { normalizeLayout } from '@/utils/layout'

const { variables } = useDesign()

const appStore = useAppStore()

const props = defineProps({
  size: propTypes.oneOf<ComponentSize>(['default', 'small', 'large']).def('default')
})

provide('configGlobal', props)

// 初始化所有主题色
onMounted(() => {
  appStore.setCssVarTheme()
})

const { width } = useWindowSize()

/**
 * 侧栏断点：
 *   <= 1024  手机/平板横屏 → 抽屉，内容区占满
 *   1025–1200 笔记本窄窗口 → 自动收成图标栏（64px），避免 200px 菜单把内容挤到 600 多
 *   > 1200   恢复用户自己的折叠状态
 *
 * autoCollapsed 只记「这次折叠是断点自动做的」，用户手动展开后不再强行折叠；
 * 窗口放大回桌面时也只还原自动折叠，不覆盖用户偏好。
 */
let autoCollapsed = false

// 监听窗口变化
watch(
  () => width.value,
  (width: number) => {
    if (width <= 1024) {
      !appStore.getMobile ? appStore.setMobile(true) : undefined
      setCssVar('--left-menu-min-width', '0')
      appStore.setCollapse(true)
      normalizeLayout(appStore.getLayout) !== 'sidebar-nav'
        ? appStore.setLayout('sidebar-nav')
        : undefined
    } else {
      appStore.getMobile ? appStore.setMobile(false) : undefined
      setCssVar('--left-menu-min-width', '64px')
      if (width <= 1200) {
        if (!appStore.getCollapse) {
          appStore.setCollapse(true)
          autoCollapsed = true
        }
      } else if (autoCollapsed) {
        appStore.setCollapse(false)
        autoCollapsed = false
      }
    }
  },
  {
    immediate: true
  }
)

// 多语言相关
const localeStore = useLocaleStore()

const currentLocale = computed(() => localeStore.currentLocale)
</script>

<template>
  <ElConfigProvider
    :namespace="variables.elNamespace"
    :locale="currentLocale.elLocale"
    :message="{ max: 5 }"
    :size="size"
  >
    <slot></slot>
  </ElConfigProvider>
</template>
