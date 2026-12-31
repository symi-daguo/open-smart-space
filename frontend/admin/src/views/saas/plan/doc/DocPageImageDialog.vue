<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    页型配图设置

    为什么按页型配而不是按页配：同一个页型在整个门店只有一张图，
    换一次全套方案立即生效。按页配的话每份方案都要单独改，没人会维护。

    这一层是「让门店能自己换」—— 之前配图写死在库里，
    想换一张图得找开发。
  -->
  <el-dialog
    :model-value="modelValue"
    title="页型配图"
    width="720px"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <p class="pim__hint">
      文案页配了图会排成「左文右图」，没配就是原来的卡片版式。
      户型页不用配 —— 那一页的主体是客户自己的户型图。
    </p>

    <div class="pim__grid">
      <div v-for="item in rows" :key="item.type" class="pim__row">
        <div class="pim__thumb">
          <img v-if="item.url" :src="item.url" alt="" />
          <Icon v-else icon="mdi:image-off-outline" :size="20" class="pim__empty-icon" />
        </div>

        <div class="pim__meta">
          <p class="pim__name">{{ item.label }}</p>
          <p class="pim__type">{{ item.type }}</p>
        </div>

        <div class="pim__actions">
          <el-upload
            :show-file-list="false"
            :auto-upload="true"
            :http-request="(opt: any) => upload(item.type, opt)"
            accept="image/*"
          >
            <el-button size="small" :loading="uploading === item.type">
              {{ item.url ? '更换' : '上传' }}
            </el-button>
          </el-upload>
          <el-button v-if="item.url" size="small" link type="danger" @click="clear(item.type)">
            移除
          </el-button>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button size="small" @click="emit('update:modelValue', false)">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getDocPageImages,
  saveDocPageImage,
  type DocPageImageVO
} from '@/api/saas/plan/doc'
import { updateFile } from '@/api/infra/file'
import { assetUrl } from '@/utils/assetUrl'

defineOptions({ name: 'DocPageImageDialog' })

const props = defineProps<{ modelValue: boolean }>()

const emit = defineEmits<{
  'update:modelValue': [boolean]
  /** 配图变了：外面要重新拉一次册子，否则预览还是旧图 */
  changed: []
}>()

/**
 * 可配图的页型
 *
 * 不含 floorplan：那一页的主体就是客户自己的户型图，再配一张只会打架。
 * 不含 cover：封面整页是标题，配图会把版面压碎。
 */
const PAGE_TYPES: Array<{ type: string; label: string }> = [
  { type: 'overview', label: '方案概览' },
  { type: 'needs', label: '需求与响应' },
  { type: 'spaces', label: '空间规划' },
  { type: 'scenes', label: '核心场景' },
  { type: 'devices', label: '设备清单' },
  { type: 'quote', label: '报价与口径' },
  { type: 'delivery', label: '落地交付' }
]

const config = ref<DocPageImageVO[]>([])
const uploading = ref('')

const rows = computed(() =>
  PAGE_TYPES.map((p) => ({
    ...p,
    url: assetUrl(config.value.find((c) => c.pageType === p.type)?.imageUrl)
  }))
)

const load = async () => {
  config.value = (await getDocPageImages()) || []
}

const upload = async (pageType: string, opt: any) => {
  uploading.value = pageType
  try {
    // RuoYi 的上传接口吃 FormData，不是裸 File
    const formData = new FormData()
    formData.append('file', opt.file)
    const url: string = await updateFile(formData)
    await saveDocPageImage({ pageType, imageUrl: url })
    await load()
    emit('changed')
    ElMessage.success('已更新，右侧预览已刷新')
  } catch (e: any) {
    ElMessage.error(e?.message || '上传失败')
  } finally {
    uploading.value = ''
  }
}

const clear = async (pageType: string) => {
  await saveDocPageImage({ pageType, imageUrl: '' })
  await load()
  emit('changed')
  ElMessage.success('已移除该页配图')
}

watch(
  () => props.modelValue,
  (v) => {
    if (v) {
      load()
    }
  }
)
</script>

<style scoped>
.pim__hint {
  margin: 0 0 14px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-secondary);
}

.pim__grid {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 52vh;
  overflow-y: auto;
}

.pim__row {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 8px 10px;
  background: var(--surface-subtle);
  border: 1px solid var(--border-subtle);
  border-radius: 8px;
}

.pim__thumb {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  overflow: hidden;
  background: var(--surface-card);
  border: 1px solid var(--border-base);
  border-radius: 6px;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.pim__empty-icon {
  color: var(--text-placeholder);
}

.pim__meta {
  flex: 1;
  min-width: 0;
}

.pim__name {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.pim__type {
  margin: 2px 0 0;
  font-size: 11px;
  color: var(--text-placeholder);
}

.pim__actions {
  display: flex;
  flex: none;
  gap: 8px;
  align-items: center;
}
</style>
