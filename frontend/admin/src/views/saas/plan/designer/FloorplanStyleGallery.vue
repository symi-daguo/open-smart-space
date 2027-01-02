<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    户型图风格画廊
    服务端滤镜生成，不依赖外部生图账号；点一个就换成画布底图。
    变体与原图同尺寸，所以切换不动房间/点位坐标。

    结构用 el-popover 而不是 el-dialog：触发器（按钮）和内容在同一个模板里，
    由 element 自己管开合，不依赖跨组件 emit —— 之前挂 el-dialog 靠父级事件打开，
    实测点了没反应（按钮不 disabled、无报错、就是不弹）。
  -->
  <el-popover
    :visible="visible"
    placement="bottom-start"
    :width="620"
    trigger="click"
    @update:visible="onVisibleChange"
  >
    <template #reference>
      <el-button :disabled="!floorplanId" title="换底图风格">
        <Icon icon="ep:magic-stick" class="mr-4px" />风格
      </el-button>
    </template>

    <div class="fsg">
      <div class="fsg-toolbar">
        <el-button type="primary" plain size="small" :loading="generating" @click="generate">
          {{ variants.length > 1 ? '重新生成全部风格' : '生成全部风格' }}
        </el-button>
        <span class="fsg-tip">服务端本地渲染，即时出图，不消耗生图额度</span>
      </div>

      <div v-loading="loading" class="fsg-grid">
        <div
          v-for="v in variants"
          :key="v.id"
          class="fsg-cell"
          :class="{ 'is-active': v.active }"
          @click="apply(v)"
        >
          <div class="fsg-thumb">
            <img :src="v.imageUrl" alt="" />
            <span v-if="v.active" class="fsg-badge">使用中</span>
          </div>
          <div class="fsg-name">{{ v.name }}</div>
        </div>
        <el-empty
          v-if="!loading && !variants.length"
          description="还没有生成风格，点上面的按钮"
          :image-size="60"
        />
      </div>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  applyFloorplanVariant,
  generateFloorplanVariants,
  listFloorplanVariants,
  type FloorplanVariant
} from '@/api/saas/plan/designer'

const props = defineProps<{ floorplanId?: number }>()
const emit = defineEmits<{ (e: 'applied'): void }>()

const visible = ref(false)
const loading = ref(false)
const generating = ref(false)
const variants = ref<FloorplanVariant[]>([])

/** 打开时拉一次已有变体；关掉不用管（下次打开会重拉） */
const onVisibleChange = (v: boolean) => {
  visible.value = v
  if (v) {
    load()
  }
}

const load = async () => {
  if (!props.floorplanId) {
    return
  }
  loading.value = true
  try {
    const data: any = await listFloorplanVariants(props.floorplanId)
    variants.value = data || []
  } finally {
    loading.value = false
  }
}

const generate = async () => {
  if (!props.floorplanId) {
    return
  }
  generating.value = true
  try {
    const data: any = await generateFloorplanVariants(props.floorplanId, 'all')
    variants.value = data || []
    ElMessage.success('风格已生成，点一个应用为底图')
  } finally {
    generating.value = false
  }
}

const apply = async (v: FloorplanVariant) => {
  if (!props.floorplanId || v.active) {
    return
  }
  await applyFloorplanVariant(props.floorplanId, v.id)
  ElMessage.success(`已切换为「${v.name}」`)
  await load()
  emit('applied')
}
</script>

<style scoped>
.fsg {
  padding: 4px;
}

.fsg-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.fsg-tip {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.fsg-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: 12px;
  min-height: 120px;
  max-height: 360px;
  overflow-y: auto;
}

.fsg-cell {
  cursor: pointer;
  border-radius: 8px;
  overflow: hidden;
  border: 2px solid transparent;
  background: var(--el-fill-color-lighter);
  transition: border-color 160ms ease-out;
}

.fsg-cell:hover {
  border-color: var(--el-color-primary-light-5);
}

.fsg-cell.is-active {
  border-color: var(--el-color-primary);
}

.fsg-thumb {
  position: relative;
  aspect-ratio: 3 / 2;
  overflow: hidden;
}

.fsg-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.fsg-badge {
  position: absolute;
  right: 6px;
  top: 6px;
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 11px;
  color: var(--color-palette-ffffff);
  background: var(--el-color-primary);
}

.fsg-name {
  padding: 8px 8px;
  font-size: 12px;
  text-align: center;
  color: var(--el-text-color-regular);
}
</style>
