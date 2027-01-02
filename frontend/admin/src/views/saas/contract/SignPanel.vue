<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="sign-panel">
    <div class="block-title">签名</div>
    <el-radio-group v-model="signMode" size="small" class="mode-switch">
      <el-radio-button value="draw">手写签名</el-radio-button>
      <el-radio-button value="upload">上传签名图</el-radio-button>
    </el-radio-group>

    <template v-if="signMode === 'draw'">
      <SignaturePad ref="padRef" :pen-width="penWidth" :height="180" />
      <div class="pad-tools">
        <span class="tool-label">笔迹</span>
        <el-slider v-model="penWidth" :min="1" :max="8" :step="0.5" class="pen-slider" />
        <el-button size="small" :disabled="disabled" @click="padRef?.undo()">撤销</el-button>
        <el-button size="small" :disabled="disabled" @click="padRef?.clear()">清空</el-button>
      </div>
      <div class="hint">导出透明 PNG 叠到 PDF 上；鼠标、触屏、手写笔都能写</div>
    </template>

    <template v-else>
      <el-upload
        class="sign-upload"
        action="#"
        accept="image/png,image/jpeg"
        :show-file-list="false"
        :http-request="handleSignatureUpload"
        :disabled="disabled || uploading"
      >
        <div v-if="signatureUrl" class="sign-preview">
          <img :src="signatureUrl" alt="" />
        </div>
        <div v-else class="upload-empty">
          <Icon icon="ep:upload" :size="18" />
          <span>{{ uploading ? '上传中…' : '上传签名图片（PNG 透明底最佳）' }}</span>
        </div>
      </el-upload>
    </template>

    <div class="block-title mt-14px">印章</div>
    <el-select v-model="sealId" placeholder="不盖章可留空" clearable class="w-full" :disabled="disabled">
      <el-option v-for="s in seals" :key="s.id" :label="s.name" :value="s.id">
        <div class="seal-option">
          <img v-if="s.imageUrl" :src="s.imageUrl" alt="" />
          <span>{{ s.name }}</span>
          <span v-if="s.isDefault" class="seal-default">默认</span>
        </div>
      </el-option>
    </el-select>

    <div class="block-title mt-14px">盖章位置</div>
    <el-radio-group v-model="position" size="small" :disabled="disabled" class="pos-group">
      <el-radio-button value="bottom-right">右下角</el-radio-button>
      <el-radio-button value="bottom-left">左下角</el-radio-button>
      <el-radio-button value="center">居中</el-radio-button>
      <el-radio-button value="custom">指定位置</el-radio-button>
    </el-radio-group>

    <div class="pos-fields">
      <div class="pos-item">
        <span class="pos-label">页码</span>
        <el-input-number v-model="signPage" :min="1" :max="99" :controls="false" class="pos-input" />
      </div>
      <div class="pos-item">
        <span class="pos-label">X</span>
        <el-input-number
          v-model="customRect.x"
          :min="0"
          :precision="1"
          :controls="false"
          :disabled="position !== 'custom'"
          class="pos-input"
        />
      </div>
      <div class="pos-item">
        <span class="pos-label">Y</span>
        <el-input-number
          v-model="customRect.y"
          :min="0"
          :precision="1"
          :controls="false"
          :disabled="position !== 'custom'"
          class="pos-input"
        />
      </div>
      <div class="pos-item">
        <span class="pos-label">宽</span>
        <el-input-number
          v-model="customRect.w"
          :min="20"
          :precision="1"
          :controls="false"
          :disabled="position !== 'custom'"
          class="pos-input"
        />
      </div>
      <div class="pos-item">
        <span class="pos-label">高</span>
        <el-input-number
          v-model="customRect.h"
          :min="20"
          :precision="1"
          :controls="false"
          :disabled="position !== 'custom'"
          class="pos-input"
        />
      </div>
    </div>
    <div class="hint">
      单位是 PDF 点（72dpi），原点在页面左下角，按 A4（595×842pt）折算；
      实际落点 {{ rect.x }}, {{ rect.y }} · {{ rect.w }}×{{ rect.h }}pt
    </div>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="sign-alert"
      title="签署后合同即锁定，正文不可再修改，请确认内容无误"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import type { UploadRequestOptions } from 'element-plus'
import { uploadContractAsset, type SealVO } from '@/api/saas/contract'
import SignaturePad from './SignaturePad.vue'

/**
 * 签署台：签名方式 + 印章 + 盖章位置
 *
 * 只负责收集参数，不调 sign 接口 —— 上传签名图、调用接口、loading 防连点都在弹窗里做，
 * 这样这个组件可以单独复用（比如以后的批量签署）。
 */

defineOptions({ name: 'ContractSignPanel' })

const props = defineProps({
  seals: { type: Array as () => SealVO[], default: () => [] },
  disabled: { type: Boolean, default: false }
})

const message = useMessage()

/** A4 纵向，单位 PDF 点；后端按 72dpi 排版，拿不到真实页尺寸时用它折算 */
const PAGE = { width: 595.28, height: 841.89 }
const SEAL_MARGIN = 40

const padRef = ref()
const signMode = ref<'draw' | 'upload'>('draw')
const penWidth = ref(3)
const signatureUrl = ref('')
const uploading = ref(false)
const signPage = ref(1)
const position = ref<'bottom-right' | 'bottom-left' | 'center' | 'custom'>('bottom-right')
const customRect = reactive({ x: 0, y: 0, w: 120, h: 120 })
const sealId = ref<number | undefined>()

const selectedSeal = computed(() => props.seals.find((s) => s.id === sealId.value))

/** 印章按原图宽高比，避免压扁；没有尺寸信息就按 120×120 方形 */
const sealSize = computed(() => {
  const w = 120
  const sourceW = Number(selectedSeal.value?.width) || 0
  const sourceH = Number(selectedSeal.value?.height) || 0
  if (!sourceW || !sourceH) return { w, h: w }
  return { w, h: Math.round((w * sourceH) / sourceW) }
})

const round = (n: number) => Math.round(n * 100) / 100

/**
 * 盖章矩形（PDF 点，左下角原点）
 *
 * 「右下角」= 距右边 SEAL_MARGIN、距底边 SEAL_MARGIN。
 * Y 从底边往上算，所以贴底就是 y = margin；若改成贴顶才需要 pageH - h - margin。
 */
const rect = computed(() => {
  const size = sealSize.value
  if (position.value === 'custom') {
    return {
      x: round(customRect.x),
      y: round(customRect.y),
      w: round(customRect.w),
      h: round(customRect.h)
    }
  }
  if (position.value === 'bottom-left') {
    return { x: SEAL_MARGIN, y: SEAL_MARGIN, w: size.w, h: size.h }
  }
  if (position.value === 'center') {
    return {
      x: round((PAGE.width - size.w) / 2),
      y: round((PAGE.height - size.h) / 2),
      w: size.w,
      h: size.h
    }
  }
  return { x: round(PAGE.width - size.w - SEAL_MARGIN), y: SEAL_MARGIN, w: size.w, h: size.h }
})

const handleSignatureUpload = async (options: UploadRequestOptions) => {
  uploading.value = true
  try {
    const url = await uploadContractAsset(options.file as File)
    if (!url) {
      message.error('签名图上传失败')
      return
    }
    signatureUrl.value = url
  } finally {
    uploading.value = false
  }
}

interface SignParams {
  sealId?: number
  signPage: number
  signX: number
  signY: number
  signW: number
  signH: number
  /** 手写笔迹的透明 PNG dataURL，由弹窗转成文件再上传 */
  signatureDataURL: string
  /** 上传模式下的签名图地址 */
  signatureUrl: string
  hasSignature: boolean
}

const collect = (): SignParams => {
  const drawn = signMode.value === 'draw' && !!padRef.value?.hasInk()
  const uploaded = signMode.value === 'upload' && !!signatureUrl.value
  return {
    sealId: sealId.value,
    signPage: signPage.value,
    signX: rect.value.x,
    signY: rect.value.y,
    signW: rect.value.w,
    signH: rect.value.h,
    signatureDataURL: drawn ? padRef.value?.toDataURL() || '' : '',
    signatureUrl: uploaded ? signatureUrl.value : '',
    hasSignature: drawn || uploaded
  }
}

/** 印章列表到了就默认选中默认章：日常签署基本都是盖它 */
watch(
  () => props.seals,
  (list) => {
    if (sealId.value || !list?.length) return
    sealId.value = list.find((s) => s.isDefault)?.id
  },
  { immediate: true }
)

defineExpose({ collect })
</script>

<style lang="scss" scoped>
.sign-panel {
  width: 380px;
  flex-shrink: 0;
}

.block-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 8px;
}

.mt-14px {
  margin-top: 16px;
}

.mode-switch {
  margin-bottom: 12px;
}

.pad-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}

.tool-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  white-space: nowrap;
}

.pen-slider {
  flex: 1;
  min-width: 80px;
}

.hint {
  margin-top: 8px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.sign-upload {
  width: 100%;
}

.sign-upload :deep(.el-upload) {
  width: 100%;
}

.upload-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  height: 90px;
  border: 1px dashed var(--border-strong, var(--color-palette-d8d8e4));
  border-radius: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.sign-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 90px;
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  border-radius: 8px;
  background: var(--color-palette-ffffff);

  img {
    max-width: 90%;
    max-height: 80%;
    object-fit: contain;
  }
}

.seal-option {
  display: flex;
  align-items: center;
  gap: 8px;

  img {
    width: 20px;
    height: 20px;
    object-fit: contain;
  }
}

.seal-default {
  font-size: 11px;
  color: var(--accent-text);
}

.pos-group {
  margin-bottom: 12px;
}

.pos-fields {
  display: flex;
  gap: 8px;
}

.pos-item {
  display: flex;
  align-items: center;
  gap: 4px;
}

.pos-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.pos-input {
  width: 62px;
}

.sign-alert {
  margin-top: 16px;
}
</style>
