<script lang="ts" setup>
import { useAppStore } from '@/store/modules/app'
import { useDesign } from '@/hooks/web/useDesign'
import { CACHE_KEY, useCache } from '@/hooks/web/useCache'
import { GlobalSearchPanel } from '@/components/GlobalSearch'

defineOptions({ name: 'APP' })

const { getPrefixCls } = useDesign()
const prefixCls = getPrefixCls('app')
const appStore = useAppStore()
const currentSize = computed(() => appStore.getCurrentSize)
const greyMode = computed(() => appStore.getGreyMode)
const { wsCache } = useCache()

// 项目要求「默认白色主题」：无缓存时强制 light，不跟随系统 prefers-color-scheme。
// 跟随系统会让 macOS 暗色外观 / headless Chrome 的用户首屏直接进暗色，
// 且 setIsDark 会把结果写回缓存固化，之后再也回不到白色（0.0.91 修正）。
// store 初值 toBool(undefined)===false 只管初始化，会被这里覆盖，所以必须改这行。
// 用户之后仍可手动切暗色：缓存存在时以缓存为准。
const setDefaultTheme = () => {
  const cached = wsCache.get(CACHE_KEY.IS_DARK)
  // 用 == null 兜住 undefined：web-storage-cache 键不存在时返回 undefined，
  // 只判 === null 会漏掉，undefined 传下去同样落到暗色分支
  appStore.setIsDark(cached == null ? false : cached)
}
setDefaultTheme()
</script>
<template>
  <ConfigGlobal :size="currentSize">
    <RouterView :class="greyMode ? `${prefixCls}-grey-mode` : ''" />
    <GlobalSearchPanel />
  </ConfigGlobal>
</template>
<style lang="scss">
$prefix-cls: #{$namespace}-app;

.size {
  width: 100%;
  height: 100%;
}

html,
body {
  @extend .size;

  padding: 0 !important;
  margin: 0;
  overflow: hidden;

  #app {
    @extend .size;
  }
}

.#{$prefix-cls}-grey-mode {
  filter: grayscale(100%);
}
</style>
