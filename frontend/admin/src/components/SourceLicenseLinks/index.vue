<script lang="ts" setup>
import { getSourceUrl, getLicenseUrl } from '@/utils/sourceUrl'

defineOptions({ name: 'SourceLicenseLinks' })

const sourceUrl = getSourceUrl()
const licenseUrl = getLicenseUrl()
</script>

<template>
  <nav class="source-license-links" aria-label="源代码与开源许可">
    <a :href="sourceUrl" target="_blank" rel="noopener noreferrer">源代码</a>
    <span class="source-license-links__dot" aria-hidden="true">·</span>
    <a :href="licenseUrl" target="_blank" rel="noopener noreferrer">AGPL-3.0 许可</a>
  </nav>
</template>

<style lang="scss" scoped>
.source-license-links {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: inherit;

  a {
    color: inherit;
    text-decoration: none;
    transition: color 0.2s ease;

    &:hover {
      color: var(--el-color-primary, var(--color-palette-2157ac));
    }
  }
}

.source-license-links__dot {
  opacity: 0.5;
}
</style>
