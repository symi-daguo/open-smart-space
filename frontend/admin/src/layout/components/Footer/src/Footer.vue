<script lang="ts" setup>
import { useAppStore } from '@/store/modules/app'
import { useBrandStore } from '@/store/modules/brand'
import { useDesign } from '@/hooks/web/useDesign'
import { SourceLicenseLinks } from '@/components/SourceLicenseLinks'

defineOptions({ name: 'Footer' })

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('footer')

const appStore = useAppStore()
const brandStore = useBrandStore()

// 添加当前年份计算属性
const currentYear = computed(() => new Date().getFullYear())

/**
 * 版权行文案
 *
 * 优先用品牌配置里填的 copyright（后台可改），没填才退化成
 * 「Copyright ©年份 品牌名」。换公司不用改代码。
 */
const copyrightText = computed(() => {
  const configured = brandStore.config?.copyright
  if (configured && configured.trim()) {
    return configured.trim()
  }
  return `Copyright ©${currentYear.value} ${appStore.getTitle}`
})

/** 备案号，没配就不显示（国内站点合规要求，开发环境通常没有） */
const icpNo = computed(() => brandStore.config?.icpNo || '')
</script>

<template>
  <div
    :class="prefixCls"
    class="min-h-[var(--app-footer-height)] flex flex-wrap items-center justify-center gap-x-3 gap-y-1 px-4 py-2 bg-[var(--app-content-bg-color)] text-center text-14px text-[var(--text-regular)] dark:bg-[var(--el-bg-color)]"
  >
    <span>{{ copyrightText }}</span>
    <span v-if="icpNo" class="ml-3">{{ icpNo }}</span>
    <SourceLicenseLinks class="footer__links" />
  </div>
</template>
