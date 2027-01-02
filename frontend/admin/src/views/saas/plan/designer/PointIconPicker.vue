<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="icon-picker">
    <!-- 搜索：135 个图标靠滚动找太慢，按中文名/关键词过滤是最短路径 -->
    <el-input
      v-model="keyword"
      size="small"
      placeholder="搜图标（吸顶 / 窗帘 / 烟感…）"
      clearable
      class="picker-search"
    />

    <div class="picker-grid">
      <!-- 「不选」也是一项：多数时候用类型默认图标就够了 -->
      <div
        class="picker-cell"
        :class="{ 'is-active': !modelValue }"
        title="按点位类型使用默认图标"
        @click="select('')"
      >
        <el-icon :size="17" :color="pointTypeMeta(pointType).color">
          <component :is="pointIcon(pointType)" />
        </el-icon>
      </div>

      <div
        v-for="icon in shownIcons"
        :key="icon.iconKey"
        class="picker-cell"
        :class="{ 'is-active': modelValue === icon.iconKey }"
        :title="`${icon.name}${icon.keywords ? '｜' + icon.keywords : ''}`"
        @click="select(icon.iconKey)"
      >
        <Icon v-if="isIconifyKey(icon.iconKey)" :icon="icon.iconKey" :size="19" />
        <img v-else-if="previewUrl(icon)" :src="previewUrl(icon)" alt="" />
        <el-icon v-else :size="17" :color="pointTypeMeta(pointType).color">
          <component :is="pointIcon(pointType)" />
        </el-icon>
        <span v-if="icon.isDefault" class="cell-dot" title="该类型默认图标" />
      </div>
    </div>

    <div class="picker-tip">
      <template v-if="loading">加载图标中…</template>
      <template v-else-if="!shownIcons.length && keyword">
        「{{ keyword }}」没有匹配的图标
      </template>
      <template v-else-if="!shownIcons.length">
        图标库还没有「{{ pointTypeMeta(pointType).label }}」类图标，先用默认图标
      </template>
      <template v-else>
        {{ shownIcons.length }} 个可选 · 当前 {{ currentName }} · 图标来自 Material Design Icons（Apache-2.0）
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 点位图标选择器
 *
 * 图标来源已从「32 个手写 SVG」换成开源图标集 Material Design Icons
 * （经项目自带的 @iconify/vue + 离线 @iconify/json 渲染，不依赖 CDN，内网可用）。
 * iconKey 存成 `mdi:ceiling-light` 这种形式，落进 plan_item.icon_key，
 * 方案重开时按 key 还原，不依赖任何本地文件路径。
 *
 * 为什么按 pointType 拉而不是一次拉全库：
 *   灯的类型下有 18 个、其他类型下有 48 个，全列出来用户要滚很久；
 *   按类型过滤后一屏就能看完，再配一个搜索框兜住「我就想找烟感」的情况。
 */
import { computed, ref, watch } from 'vue'
import { getPointIconListAll, type PointIconVO } from '@/api/saas/product/pointIcon'
import { iconRenderUrl, isIconifyKey } from './usePointIconMap'
import { pointIcon, pointTypeMeta } from './constants'

defineOptions({ name: 'PointIconPicker' })

const props = defineProps<{
  pointType: number
  modelValue: string
}>()
const emit = defineEmits<{
  (e: 'update:modelValue', v: string): void
}>()

const loading = ref(false)
const icons = ref<PointIconVO[]>([])
const keyword = ref('')

// 解析逻辑与画布共用一份（usePointIconMap.iconRenderUrl），避免两处各写一遍后漂移
const previewUrl = (icon: PointIconVO): string => iconRenderUrl(icon)

const shownIcons = computed(() => {
  const kw = keyword.value.trim()
  if (!kw) {
    return icons.value
  }
  return icons.value.filter(
    (i) => (i.name || '').includes(kw) || (i.keywords || '').includes(kw) || (i.iconKey || '').includes(kw)
  )
})

const currentName = computed(() => {
  if (!props.modelValue) {
    return '默认图标'
  }
  return icons.value.find((i) => i.iconKey === props.modelValue)?.name || props.modelValue
})

const load = async () => {
  loading.value = true
  try {
    // 带 keyword 时跨类型搜：否则「烟感」在灯类型下永远搜不到
    const type = keyword.value.trim() ? undefined : props.pointType
    icons.value = (await getPointIconListAll(type)) || []
  } catch {
    // 图标库拉不到不能挡住画图：退化成「只有默认图标」，
    // 点位照样能放，只是图标都长一样。
    icons.value = []
  } finally {
    loading.value = false
  }
}

/** 搜索时放开类型限制，清空搜索再收回本类型 */
watch(keyword, () => load())

/**
 * 切类型时重新拉图标，并清掉已选 key
 *
 * 不清的话会出现「类型是开关、图标却是吸顶灯」的组合，
 * 存进 plan_item 之后按类型统计与实际图标对不上。
 */
watch(
  () => props.pointType,
  () => {
    keyword.value = ''
    emit('update:modelValue', '')
    load()
  },
  { immediate: true }
)

const select = (key: string) => {
  emit('update:modelValue', key)
}
</script>

<style lang="scss" scoped>
.picker-search {
  margin-bottom: 8px;
}

.picker-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 4px;
  /* 图标变多后不能无限拉长面板，超出就内部滚动 */
  max-height: 192px;
  overflow-y: auto;
}

.picker-cell {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 30px;
  cursor: pointer;
  background: var(--surface-card);
  border: 1px solid var(--border-color, var(--color-palette-ebeef5));
  border-radius: 4px;
  transition: all 0.12s ease;

  img {
    max-width: 20px;
    max-height: 20px;
    object-fit: contain;
  }

  &:hover {
    border-color: var(--color-palette-c7d2fe);
    background: var(--state-info-bg);
  }

  &.is-active {
    background: var(--state-info-bg);
    border-color: var(--accent-text);
  }
}

/* 默认图标右上角一个小点：让用户知道「不选的时候会用它」 */
.cell-dot {
  position: absolute;
  top: 2px;
  right: 2px;
  width: 5px;
  height: 5px;
  background: var(--el-color-primary);
  border-radius: 50%;
}

.picker-tip {
  margin-top: 4px;
  overflow: hidden;
  font-size: 10px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  white-space: nowrap;
  text-overflow: ellipsis;
}
</style>
