<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="image-manager" v-loading="loading">
    <div v-if="!productId" class="empty-tip">
      产品还没保存，先点「确定」保存后再回来传图 —— 图片要挂在产品 id 上。
    </div>

    <template v-else>
      <div class="manager-head">
        <div class="head-left">
          共 <b>{{ images.length }}</b> 张
          <span class="head-hint">第一张是主图，会同步到产品列表的缩略图；拖拽可调整顺序</span>
        </div>
        <el-upload
          :action="uploadUrl"
          :http-request="httpRequest"
          :show-file-list="false"
          :multiple="true"
          accept="image/*"
          :before-upload="beforeUpload"
          :on-success="handleUploadSuccess"
          :on-error="handleUploadError"
          :disabled="uploading"
        >
          <el-button type="primary" plain :loading="uploading">
            <Icon icon="ep:upload" class="mr-5px" /> 上传图片
          </el-button>
        </el-upload>
      </div>

      <el-empty v-if="images.length === 0 && !loading" description="还没有图片" :image-size="70" />

      <div v-else class="image-grid" @dragover.prevent>
        <div
          v-for="(element, index) in images"
          :key="element.id ?? element.url"
          class="image-card"
          :class="{
            'image-card--main': element.main,
            'image-card--ghost': dragIndex === index,
            'image-card--over': overIndex === index && dragIndex !== index
          }"
          :data-image-index="index"
          draggable="true"
          @dragstart="onNativeDragStart(index, $event)"
          @dragover.prevent="onNativeDragOver(index)"
          @drop.prevent="onNativeDrop(index)"
          @dragend="onNativeDragEnd"
        >
          <span
            class="drag-handle"
            title="拖拽排序"
            aria-label="拖拽排序"
            role="button"
            @pointerdown="onHandlePointerDown(index, $event)"
            @dragstart.prevent.stop
          ></span>
            <!-- 主图角标：客户选产品第一眼看的就是这张，必须一眼能认出来 -->
            <span v-if="element.main" class="main-badge">主图</span>

            <div class="thumb" @click="preview(element.url)">
              <img :src="element.url" alt="" />
            </div>

            <div class="card-body">
              <el-select
                :model-value="element.imageType"
                size="small"
                class="w-full"
                @change="(v: number) => handleTypeChange(element, v)"
              >
                <el-option
                  v-for="opt in IMAGE_TYPE_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>

              <div class="card-actions">
                <el-tooltip :content="element.main ? '已经是主图' : '设为主图'" placement="top">
                  <el-button
                    link
                    :type="element.main ? 'warning' : 'primary'"
                    :disabled="element.main"
                    @click="handleSetMain(element)"
                  >
                    <Icon :icon="element.main ? 'ep:star-filled' : 'ep:star'" />
                  </el-button>
                </el-tooltip>
                <el-tooltip content="查看大图" placement="top">
                  <el-button link type="primary" @click="preview(element.url)">
                    <Icon icon="ep:zoom-in" />
                  </el-button>
                </el-tooltip>
                <el-tooltip content="删除" placement="top">
                  <el-button link type="danger" @click="handleDelete(element)">
                    <Icon icon="ep:delete" />
                  </el-button>
                </el-tooltip>
              </div>
            </div>
          </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import type { UploadProps } from 'element-plus'
import { createImageViewer } from '@/components/ImageViewer'
import { useUpload } from '@/components/UploadFile/src/useUpload'
import {
  IMAGE_TYPE_OPTIONS,
  batchCreateImage,
  deleteImage,
  getImageList,
  setMainImage,
  updateImage,
  updateImageSort,
  type ProductImageVO
} from '@/api/saas/product/image'

defineOptions({ name: 'ProductImageManager' })

const props = defineProps<{
  /** 产品 id：新建产品时还没有 id，父组件会先显示提示 */
  productId?: string
  /** 上传的图片默认归到哪个分组（可空） */
  groupId?: string
}>()

const message = useMessage()
const { uploadUrl, httpRequest } = useUpload()

/**
 * 主图变化一定要通知父组件
 *
 * 主图是写在 prd_product_image 上的，而父组件的表单里还留着一份 prd_product.image_url 的副本。
 * 不同步的话，用户「传图 → 设主图 → 点确定」时父组件会把旧地址写回去，
 * 刚设好的主图被悄无声息地覆盖掉。
 */
const emit = defineEmits<{ mainChanged: [url: string | null] }>()

const loading = ref(false)
const uploading = ref(false)
const images = ref<ProductImageVO[]>([])

/** 多选上传时文件是一个个回调的，攒 300ms 合成一次 batch-create，少发几次请求 */
const pendingUrls = ref<string[]>([])
let flushTimer: ReturnType<typeof setTimeout> | undefined

const load = async () => {
  if (!props.productId) {
    images.value = []
    emit('mainChanged', null)
    return
  }
  loading.value = true
  try {
    images.value = (await getImageList({ productId: props.productId })) || []
  } finally {
    loading.value = false
  }
  // 拉完就把当前主图告诉父组件：上传、设主图、删主图、改类型最终都会走到这里
  emit('mainChanged', images.value.find((img) => img.main)?.url ?? null)
}

watch(() => props.productId, load, { immediate: true })

// 弹窗重新打开同一个产品时 productId 没变，watch 不会触发，父组件用 refresh 主动拉一次
defineExpose({ refresh: load })

onBeforeUnmount(() => {
  if (flushTimer) clearTimeout(flushTimer)
  removePointerListeners()
})

const beforeUpload: UploadProps['beforeUpload'] = (file) => {
  const isImage = file.type.startsWith('image/')
  if (!isImage) {
    message.warning('只能上传图片')
    return false
  }
  if (file.size / 1024 / 1024 > 10) {
    message.warning('单张图片不能超过 10MB')
    return false
  }
  return true
}

const handleUploadSuccess: UploadProps['onSuccess'] = (res: any) => {
  const url = res?.data
  if (!url) {
    message.error('上传成功但没拿到图片地址，请重试')
    return
  }
  pendingUrls.value.push(url)
  uploading.value = true
  if (flushTimer) clearTimeout(flushTimer)
  flushTimer = setTimeout(flushUpload, 300)
}

const flushUpload = async () => {
  const urls = pendingUrls.value
  pendingUrls.value = []
  try {
    if (urls.length > 0 && props.productId) {
      await batchCreateImage({ productId: props.productId, urls, groupId: props.groupId })
      await load()
    }
  } finally {
    uploading.value = false
  }
}

const handleUploadError = () => {
  uploading.value = false
  message.error('图片上传失败，请重试')
}

const preview = (url: string) => {
  createImageViewer({ zIndex: 9999999, urlList: [url] })
}

/** 改类型：改成「主图」时后端会自动把旧主图降级，并把产品 image_url 换成这张 */
const handleTypeChange = async (item: ProductImageVO, imageType: number) => {
  if (!item.id || imageType === item.imageType) return
  await updateImage({ id: item.id, imageType })
  await load()
}

const handleSetMain = async (item: ProductImageVO) => {
  if (!props.productId || !item.id || item.main) return
  await setMainImage(props.productId, item.id)
  message.success('已设为主图，产品列表的缩略图已同步更新')
  await load()
}

const handleDelete = async (item: ProductImageVO) => {
  if (!item.id) return
  await message.delConfirm('删除后不可恢复，确定删除这张图片吗？')
  await deleteImage(item.id)
  message.success('已删除')
  await load()
}

// ============ 排序：桌面原生 HTML5 拖拽 + 触屏/指针手柄拖拽（不依赖 Vue 2 版 vuedraggable） ============

const dragIndex = ref<number | null>(null)
const overIndex = ref<number | null>(null)

/** 把 from 位置的元素移动到 to 位置，返回新数组 */
const moveItem = <T,>(list: T[], from: number, to: number): T[] => {
  const next = [...list]
  const [item] = next.splice(from, 1)
  next.splice(to, 0, item!)
  return next
}

/** 拖拽结束后按新顺序整体提交，避免每拖一次发 N 个请求 */
const persistSort = async () => {
  const list = images.value
    .map((img, index) => ({ id: img.id!, sort: index + 1 }))
    .filter((item) => !!item.id)
  if (list.length === 0) return
  await updateImageSort(list)
  await load()
}

const onNativeDragStart = (index: number, e: DragEvent) => {
  dragIndex.value = index
  overIndex.value = index
  e.dataTransfer?.setData('text/plain', String(index))
  if (e.dataTransfer) e.dataTransfer.effectAllowed = 'move'
}

const onNativeDragOver = (index: number) => {
  if (dragIndex.value === null) return
  overIndex.value = index
}

const onNativeDrop = async (index: number) => {
  const from = dragIndex.value
  dragIndex.value = null
  overIndex.value = null
  if (from === null || from === index) return
  images.value = moveItem(images.value, from, index)
  await persistSort()
}

const onNativeDragEnd = () => {
  dragIndex.value = null
  overIndex.value = null
}

// 触屏与鼠标都可用的手柄拖拽：不依赖浏览器原生 DnD，避免移动端触摸完全不触发
let pointerDrag: { pointerId: number; from: number; over: number; active: boolean } | null = null

const removePointerListeners = () => {
  window.removeEventListener('pointermove', onHandlePointerMove)
  window.removeEventListener('pointerup', onHandlePointerUp)
  window.removeEventListener('pointercancel', onHandlePointerCancel)
}

const endPointerDrag = () => {
  removePointerListeners()
  pointerDrag = null
  dragIndex.value = null
  overIndex.value = null
}

const onHandlePointerDown = (index: number, e: PointerEvent) => {
  if (e.button !== 0 && e.pointerType === 'mouse') return
  e.preventDefault()
  e.stopPropagation()
  removePointerListeners()
  pointerDrag = { pointerId: e.pointerId, from: index, over: index, active: false }
  window.addEventListener('pointermove', onHandlePointerMove, { passive: false })
  window.addEventListener('pointerup', onHandlePointerUp)
  window.addEventListener('pointercancel', onHandlePointerCancel)
}

const locateCardIndex = (x: number, y: number): number | null => {
  const el = document.elementFromPoint(x, y)?.closest('.image-card') as HTMLElement | null
  const raw = el?.dataset.imageIndex
  return raw === undefined ? null : Number(raw)
}

const onHandlePointerMove = (e: PointerEvent) => {
  if (!pointerDrag || e.pointerId !== pointerDrag.pointerId) return
  e.preventDefault()
  if (!pointerDrag.active) {
    pointerDrag.active = true
    dragIndex.value = pointerDrag.from
  }
  const target = locateCardIndex(e.clientX, e.clientY)
  if (target !== null) {
    pointerDrag.over = target
    overIndex.value = target
  }
}

const onHandlePointerUp = async (e: PointerEvent) => {
  if (!pointerDrag || e.pointerId !== pointerDrag.pointerId) return
  const { from, over, active } = pointerDrag
  endPointerDrag()
  if (!active || from === over) return
  images.value = moveItem(images.value, from, over)
  await persistSort()
}

const onHandlePointerCancel = (e: PointerEvent) => {
  if (!pointerDrag || e.pointerId !== pointerDrag.pointerId) return
  endPointerDrag()
}
</script>

<style lang="scss" scoped>
.image-manager {
  min-height: 60px;
}

.image-card {
  position: relative;
  touch-action: manipulation;
}

.drag-handle {
  position: absolute;
  top: 6px;
  right: 6px;
  z-index: 2;
  width: 26px;
  height: 26px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.86);
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  cursor: grab;
  touch-action: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;

  &::before {
    content: '';
    width: 10px;
    height: 14px;
    background-image: radial-gradient(currentColor 1.2px, transparent 1.2px);
    background-size: 5px 5px;
    color: var(--color-palette-8a909c);
  }

  &:active {
    cursor: grabbing;
  }
}

.image-card--ghost {
  opacity: 0.45;
}

.image-card--over {
  outline: 2px solid var(--el-color-primary, var(--color-palette-409eff));
  outline-offset: 2px;
}

.empty-tip {
  padding: 16px 16px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  background: var(--surface-subtle);
  border: 1px dashed var(--border-base);
  border-radius: 8px;
}

.manager-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;

  .head-left {
    font-size: 13px;
    color: var(--text-regular, var(--color-palette-4a4a5c));

    b {
      color: var(--text-primary, var(--color-palette-17407f));
    }
  }

  .head-hint {
    margin-left: 8px;
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.image-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(132px, 1fr));
  gap: 12px;
}

.image-card {
  position: relative;
  border: 1px solid var(--border-light, var(--color-palette-f0f0f6));
  border-radius: 8px;
  overflow: hidden;
  background: var(--color-palette-ffffff);
  transition: box-shadow 0.15s ease;

  &:hover {
    box-shadow: 0 4px 14px rgb(33 87 172 / 12%);
  }

  &--main {
    border-color: var(--color-palette-f59e0b);
  }

  &--ghost {
    opacity: 0.5;
  }
}

.main-badge {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 2;
  padding: 4px 8px;
  font-size: 11px;
  color: var(--color-palette-ffffff);
  background: linear-gradient(90deg, var(--color-palette-f59e0b), var(--color-palette-f97316));
  border-bottom-right-radius: 8px;
}

.thumb {
  height: 110px;
  cursor: zoom-in;
  background: var(--color-palette-f7f7fb);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
  }
}

.card-body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
  padding: 8px 8px;
  border-top: 1px solid var(--border-light, var(--color-palette-f0f0f6));

  .el-select {
    flex: 1;
    min-width: 74px;
  }
}

.card-actions {
  display: flex;
  align-items: center;
  white-space: nowrap;
}
</style>
