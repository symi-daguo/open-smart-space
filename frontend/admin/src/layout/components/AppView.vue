<script lang="ts" setup>
import { useTagsViewStore } from '@/store/modules/tagsView'
import { useAppStore } from '@/store/modules/app'
import { Footer } from '@/layout/components/Footer'
import { SourceLicenseLinks } from '@/components/SourceLicenseLinks'
import NetworkStatusBar from '@/components/AppFeedback/NetworkStatusBar.vue'
import RouteErrorBoundary from '@/components/AppFeedback/RouteErrorBoundary.vue'
import FmsAccountSetSwitch from '@/views/fms/components/account-set/FmsAccountSetSwitch.vue'
import { useMediaQuery } from '@/hooks/web/useMediaQuery'
import { clearUiError } from '@/utils/uiFeedback'

defineOptions({ name: 'AppView' })

const appStore = useAppStore()
const route = useRoute()

const footer = computed(() => appStore.getFooter)

const tagsViewStore = useTagsViewStore()

const isNarrow = useMediaQuery('(max-width: 1024px)')
const showFmsMobileFilter = computed(
  () => isNarrow.value && (route.path === '/fms' || route.path.startsWith('/fms/'))
)

// 切换页面后清掉上一页遗留的接口错误反馈，避免新页面误显示错误态
watch(
  () => route.fullPath,
  () => clearUiError()
)

const getCaches = computed((): string[] => {
  return tagsViewStore.getCachedViews
})

//region 无感刷新
const routerAlive = ref(true)
// 无感刷新，防止出现页面闪烁白屏
const reload = () => {
  routerAlive.value = false
  nextTick(() => (routerAlive.value = true))
}
// 为组件后代提供刷新方法
provide('reload', reload)

// 全局错误态 / 空态里的“重新加载”按钮：只重建当前路由组件，不刷新整页、不丢标签页
const handleRefreshView = () => reload()
onMounted(() => window.addEventListener('app:refresh-view', handleRefreshView))
onBeforeUnmount(() => window.removeEventListener('app:refresh-view', handleRefreshView))
//endregion
</script>

<template>
  <section
    class="box-border p-[var(--app-content-padding)] w-full bg-[var(--app-content-bg-color)] !min-h-[calc(100vh-var(--top-tool-height)-var(--tags-view-height)-var(--app-footer-height))] pb-0"
  >
    <div class="v-app-view__inner">
      <!-- FMS ≤1024px：账套选择器从顶栏移到页面筛选行，顶栏操作项统一 44×44 -->
      <FmsAccountSetSwitch v-if="showFmsMobileFilter" variant="filter" />
      <NetworkStatusBar />
      <RouteErrorBoundary>
        <router-view v-if="routerAlive">
          <template #default="{ Component, route }">
            <!--
              全局页面过渡。
              之前页面切换是硬切，点击菜单内容区瞬间替换，没有任何过渡，
              这是「交互差点意思」最直接的来源。
              Transition 必须包在 keep-alive 外面（Vue 官方支持这个顺序），
              反过来会把缓存的组件实例丢掉。
              mode="out-in" 让旧页先退再进，避免两页重叠导致高度跳动。
            -->
            <Transition name="zz-page" mode="out-in" appear>
              <keep-alive :include="getCaches">
                <component :is="Component" :key="route.meta.viewKey || route.fullPath" />
              </keep-alive>
            </Transition>
          </template>
        </router-view>
      </RouteErrorBoundary>
    </div>
  </section>
  <Footer v-if="footer" />
  <footer
    v-else
    class="zz-compliance-bar flex min-h-[var(--app-footer-height)] items-center justify-center bg-[var(--app-content-bg-color)] px-4 py-2 text-center text-12px leading-normal text-[var(--text-regular)] dark:bg-[var(--el-bg-color)]"
  >
    <SourceLicenseLinks />
  </footer>
</template>

<style>
/* 超宽屏（≥2560）内容区最大宽度居中，避免表格与卡片无限拉宽；1920 及以下保持 100% 流体 */
.v-app-view__inner {
  width: 100%;
  max-width: var(--layout-content-max-width, 2080px);
  margin-inline: auto;
}

/*
 * 全局页面过渡。
 *
 * 必须放在非 scoped 段：Transition 的 enter/leave class 是加在「子组件根元素」上的，
 * 而那个元素只带子组件自己的 data-v，用 scoped 写会变成
 * `.zz-page-enter-from[data-v-AppView]`，永远匹配不到 → 动效静默失效。
 *
 * 只动 opacity 与 transform（GPU 合成），不动 height/margin（会触发整页重排）。
 * mode="out-in" 下离开 140ms、进入 220ms，切换感知上是「一收一放」。
 */
.zz-page-enter-active {
  transition: opacity 0.22s ease, transform 0.22s ease;
}
.zz-page-leave-active {
  transition: opacity 0.14s ease;
}
.zz-page-enter-from {
  opacity: 0;
  transform: translate3d(0, 8px, 0);
}
.zz-page-leave-to {
  opacity: 0;
}

@media (prefers-reduced-motion: reduce) {
  .zz-page-enter-active,
  .zz-page-leave-active {
    transition: none !important;
  }
  .zz-page-enter-from {
    transform: none;
  }
}
</style>
<style>
/* 所有 v-loading 覆盖层补充文字反馈（保留 Element Plus  spinner 的同时告知用户正在加载） */
.el-loading-mask .el-loading-spinner::after {
  display: block;
  margin-top: 10px;
  font-size: var(--text-xs, 12px);
  color: var(--color-text-secondary, var(--el-text-color-secondary));
  content: '正在加载，请稍候…';
}

@media (prefers-reduced-motion: reduce) {
  .el-loading-spinner .circular {
    animation: none !important;
  }
}
</style>