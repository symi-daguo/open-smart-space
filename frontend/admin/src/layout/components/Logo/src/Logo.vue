<script lang="ts" setup>
import { useBrandLogoPair } from '@/utils/brandLogo'
import { computed, onMounted, ref, unref, watch } from 'vue'
import { useAppStore } from '@/store/modules/app'
import { useBrandStore } from '@/store/modules/brand'
import { useDesign } from '@/hooks/web/useDesign'
import { getLayoutRenderMode, isHeaderNavLayout } from '@/utils/layout'

defineOptions({ name: 'Logo' })

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('logo')

const appStore = useAppStore()
const brandStore = useBrandStore()

/**
 * 侧栏 Logo 图：浅色版 / 深色版各一张
 *
 * 为什么用「两张图 + CSS 切换」而不是 JS 判断 store：
 *   深色主题下侧栏是 palette-141414，深色图形的 logo 贴上去几乎看不见；
 *   反过来浅色图形贴白底也一样。所以要分两套。
 *   但判断用 CSS（html.dark）而不是 appStore.getIsDark ——
 *   class 是唯一真相源，store 状态和 DOM 有可能不同步
 *   （实测截图/自动化环境里就不同步，导致深色下一直显示浅色 logo）。
 */
const { light: logoLightSrc, dark: logoDarkSrc } = useBrandLogoPair()

const show = ref(true)

const title = computed(() => appStore.getTitle)

const layout = computed(() => appStore.getLayout)

const collapse = computed(() => appStore.getCollapse)

onMounted(() => {
  if (unref(collapse)) show.value = false
})

watch(
  () => collapse.value,
  (collapse: boolean) => {
    if (
      getLayoutRenderMode(unref(layout)) === 'topLeft' ||
      getLayoutRenderMode(unref(layout)) === 'cutMenu'
    ) {
      show.value = true
      return
    }
    if (!collapse) {
      setTimeout(() => {
        show.value = !collapse
      }, 400)
    } else {
      show.value = !collapse
    }
  }
)

watch(
  () => layout.value,
  (layout) => {
    const renderMode = getLayoutRenderMode(layout)
    if (renderMode === 'top' || renderMode === 'cutMenu') {
      show.value = true
    } else {
      if (unref(collapse)) {
        show.value = false
      } else {
        show.value = true
      }
    }
  }
)
</script>

<template>
  <div>
    <router-link
      :class="[
        prefixCls,
        getLayoutRenderMode(layout) !== 'classic' ? `${prefixCls}__Top` : '',
        'flex !h-[var(--logo-height)] items-center cursor-pointer pl-8px relative decoration-none overflow-hidden logo-brand-bar'
      ]"
      to="/"
    >
      <img
        :class="[
          'logo-brand-img h-[calc(var(--logo-height)-10px)] w-[calc(var(--logo-height)-10px)] rounded-6px flex-shrink-0',
          { 'logo-brand-img--only-light': !logoDarkSrc }
        ]"
        :src="logoLightSrc"
      />
      <img
        v-if="logoDarkSrc"
        class="logo-brand-img logo-brand-img--dark h-[calc(var(--logo-height)-10px)] w-[calc(var(--logo-height)-10px)] rounded-6px flex-shrink-0"
        :src="logoDarkSrc"
      />
      <div
        v-if="show"
        :class="[
          'ml-10px text-16px font-700',
          {
            'text-[var(--logo-title-text-color)]': getLayoutRenderMode(layout) === 'classic',
            'text-[var(--top-header-text-color)]':
              getLayoutRenderMode(layout) === 'topLeft' ||
              isHeaderNavLayout(layout) ||
              getLayoutRenderMode(layout) === 'cutMenu'
          }
        ]"
      >
        {{ title }}
      </div>
    </router-link>
  </div>
</template>
