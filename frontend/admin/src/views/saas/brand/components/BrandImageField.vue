<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script lang="ts" setup>
/**
 * 品牌图片字段：上传 + 尺寸校验 + 实时预览
 *
 * 为什么单独抽一个组件：
 *   原来这 5 个字段都是一行 `<el-input placeholder="图片地址">`，
 *   客户要换 logo 得先去「文件管理」上传、再复制一长串 URL 粘回来，
 *   而且完全不知道自己该做多大的图。抽出来以后每张图都有：
 *   上传按钮、推荐尺寸、当前实际尺寸、用错尺寸的即时警告。
 */
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import UploadImg from '@/components/UploadFile/src/UploadImg.vue'

defineOptions({ name: 'BrandImageField' })

const props = defineProps<{
  modelValue: string
  /** 推荐尺寸，如 '240x240' */
  recommend: string
  /** 用途说明，显示在下方 */
  hint: string
  /** 预览框宽高（CSS），默认正方形 96px */
  boxWidth?: string
  boxHeight?: string
  /** 允许的文件类型 */
  accept?: string[]
}>()

const emit = defineEmits<{ 'update:modelValue': [string] }>()

const actual = ref<{ w: number; h: number } | null>(null)

/** 推荐尺寸解析成数字，用于判断偏差 */
const rec = computed(() => {
  const [w, h] = props.recommend.split('x').map(Number)
  return { w, h }
})

/**
 * 判定当前图的规格是否合适。
 * 不硬性拦截 —— 有人就是想用 400×400 的图，只要不是明显偏小（放大后糊）就放行，
 * 只在「短边不到推荐值一半」时给警告，因为那必然发虚。
 */
const status = computed(() => {
  if (!actual.value) return 'unknown'
  const minEdge = Math.min(actual.value.w, actual.value.h)
  const recMin = Math.min(rec.value.w, rec.value.h)
  if (minEdge < recMin / 2) return 'too-small'
  if (minEdge < recMin) return 'slightly-small'
  return 'ok'
})

const statusText = computed(() => {
  if (!actual.value) return ''
  const { w, h } = actual.value
  const ratio = (w / h).toFixed(2)
  const base = `当前 ${w} × ${h}（比例 ${ratio}）`
  if (status.value === 'too-small') return `${base}，比推荐值小太多，放大后会模糊`
  if (status.value === 'slightly-small') return `${base}，略小于推荐值，高分屏可能发虚`
  return `${base}，规格合适`
})

const statusColor = computed(
  () =>
    ({
      'too-small': 'var(--danger-text)',
      'slightly-small': 'var(--warning-text)',
      ok: 'var(--success-text)',
      unknown: 'var(--text-secondary)'
    })[status.value]
)

/** 图片加载后记录真实像素尺寸 */
const probe = (url: string) => {
  actual.value = null
  if (!url) return
  const img = new Image()
  img.onload = () => {
    actual.value = { w: img.naturalWidth, h: img.naturalHeight }
  }
  img.onerror = () => {
    actual.value = null
    ElMessage.warning('图片无法加载，请检查地址是否可访问')
  }
  img.src = url
}

watch(() => props.modelValue, probe, { immediate: true })

const onUpdate = (v: string) => emit('update:modelValue', v)
</script>

<template>
  <div class="brand-image-field">
    <div class="field-main">
      <UploadImg
        :model-value="modelValue"
        :width="boxWidth || '96px'"
        :height="boxHeight || '96px'"
        :file-type="accept || ['image/png', 'image/jpeg', 'image/webp', 'image/svg+xml']"
        :file-size="1"
        :show-btn-text="false"
        directory="brand"
        @update:model-value="onUpdate"
      />
      <div class="field-meta">
        <div class="meta-line">
          <span class="meta-label">推荐尺寸</span>
          <code>{{ recommend }}</code>
        </div>
        <div class="meta-line">
          <span class="meta-label">格式</span>
          <span>PNG（透明底最佳）或 SVG</span>
        </div>
        <div class="meta-hint">{{ hint }}</div>
        <div v-if="modelValue && statusText" class="meta-status" :style="{ color: statusColor }">
          {{ statusText }}
        </div>
        <div v-else-if="!modelValue" class="meta-status empty">未上传，将使用系统默认图标</div>
      </div>
    </div>
    <!-- 保留手填 URL 的口子：老客户已经存过外链，允许继续直接粘 -->
    <el-input
      :model-value="modelValue"
      class="url-input"
      placeholder="也可以直接粘贴图片地址"
      clearable
      @update:model-value="onUpdate"
    />
  </div>
</template>

<style lang="scss" scoped>
.brand-image-field {
  width: 100%;
}

.field-main {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.field-meta {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-secondary);
}

.meta-line {
  display: flex;
  gap: 8px;
  align-items: center;

  .meta-label {
    flex-shrink: 0;
    width: 56px;
    color: var(--text-placeholder);
  }

  code {
    padding: 0 6px;
    font-family: var(--el-font-family-mono, ui-monospace, monospace);
    color: var(--text-primary);
    background: var(--surface-subtle);
    border-radius: 4px;
  }
}

.meta-hint {
  margin-top: 2px;
  color: var(--text-placeholder);
}

.meta-status {
  margin-top: 4px;

  &.empty {
    color: var(--text-placeholder);
  }
}

.url-input {
  margin-top: 10px;
}
</style>
