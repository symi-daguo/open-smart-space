<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="签署合同"
    width="min(1120px, calc(100vw - 24px))"
    top="4vh"
    :close-on-click-modal="false"
    append-to-body
    destroy-on-close
    @closed="onClosed"
  >
    <div v-loading="loading" class="sign-body">
      <div class="pdf-col">
        <div class="col-head">
          <span class="col-title">{{ contract?.title || '合同正文' }}</span>
          <span v-if="contract?.contractNo" class="col-sub">{{ contract.contractNo }}</span>
        </div>
        <div class="pdf-frame">
          <iframe v-if="pdfSrc" :src="pdfSrc" title="合同 PDF 预览"></iframe>
          <el-empty v-else-if="!loading" :image-size="70" description="暂无 PDF，请先生成合同 PDF" />
        </div>
      </div>

      <div class="panel-col">
        <div v-if="payment" class="pay-summary">
          <span>合同额 {{ formatMoney(payment.contractAmount) }}</span>
          <span>已收 {{ formatMoney(payment.receivedAmount) }}</span>
          <span>未收 {{ formatMoney(payment.unreceivedAmount) }}</span>
        </div>
        <SignPanel ref="panelRef" :seals="sealList" :disabled="submitting" />
      </div>
    </div>

    <template #footer>
      <el-button :disabled="submitting" @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" :disabled="submitting" @click="submit">
        {{ submitting ? '签署中…' : '确认签署' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  downloadContract,
  getContractPaymentSummary,
  getSealList,
  signContract,
  uploadContractAsset,
  type ContractPaymentVO,
  type ContractVO,
  type SealVO
} from '@/api/saas/contract'
import { formatMoney } from '@/utils/format'
import { dataURLToFile } from './shared'
import SignPanel from './SignPanel.vue'

defineOptions({ name: 'ContractSignDialog' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const loading = ref(false)
const submitting = ref(false)
const panelRef = ref()
const contract = ref<ContractVO | null>(null)
const sealList = ref<SealVO[]>([])
/** 签署台同时展示合同额 / 已收 / 未收，业务签字前能看到回款状态 */
const payment = ref<ContractPaymentVO | null>(null)

/** 下载回来的 PDF blob 地址；用 ref 而不是普通变量，否则 computed 不重算，iframe 永远空白 */
const pdfBlobUrl = ref('')

const pdfSrc = computed(
  () => pdfBlobUrl.value || contract.value?.signedPdfUrl || contract.value?.pdfUrl || ''
)

const loadPdf = async (id: number) => {
  loading.value = true
  try {
    const blob = await downloadContract(id)
    if (blob && blob.size > 0) pdfBlobUrl.value = URL.createObjectURL(blob)
  } catch {
    // 下载失败就退回直连 pdfUrl（未生成的合同本来就没有 PDF）
  } finally {
    loading.value = false
  }
}

const releaseBlob = () => {
  if (pdfBlobUrl.value) {
    URL.revokeObjectURL(pdfBlobUrl.value)
    pdfBlobUrl.value = ''
  }
}

const open = async (data: ContractVO) => {
  // 上一份的 blob 必须放掉，否则预览可能还是旧合同
  releaseBlob()
  contract.value = data
  sealList.value = []
  dialogVisible.value = true
  loading.value = true
  try {
    sealList.value = await getSealList()
  } finally {
    loading.value = false
  }
  if (data.id) {
    // 收款汇总失败不阻断签署，只是不显示那块金额信息
    payment.value = await getContractPaymentSummary(data.id).catch(() => null)
    await loadPdf(data.id)
  }
}

const onClosed = () => {
  releaseBlob()
  contract.value = null
  sealList.value = []
  payment.value = null
}

const submit = async () => {
  // 防连点：按钮已经 loading + disabled，这里再兜一层，避免轮询/回车触发二次提交
  if (submitting.value) return
  const current = contract.value
  if (!current?.id) return

  const params = panelRef.value?.collect()
  if (!params) return
  if (!params.hasSignature && !params.sealId) {
    message.warning('请先手写签名、上传签名图，或选择印章')
    return
  }

  submitting.value = true
  try {
    let signatureImageUrl = params.signatureUrl
    // 手写板给的是 dataURL，signatureImageUrl 必须是可访问地址，先落文件服务
    if (params.signatureDataURL) {
      const file = dataURLToFile(params.signatureDataURL, `sign-${current.id}.png`)
      if (file) signatureImageUrl = await uploadContractAsset(file)
    }

    await signContract({
      id: current.id,
      sealId: params.sealId || undefined,
      signPage: params.signPage,
      signX: params.signX,
      signY: params.signY,
      signW: params.signW,
      signH: params.signH,
      signatureImageUrl: signatureImageUrl || undefined
    })
    message.success('签署完成')
    dialogVisible.value = false
    emit('success')
  } finally {
    // 失败也要解锁，否则一次报错后按钮永久转圈
    submitting.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.sign-body {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.pdf-col {
  flex: 1;
  min-width: 0;
}

.col-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
}

.col-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.col-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.pdf-frame {
  height: 68vh;
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  border-radius: 8px;
  overflow: hidden;
  background: var(--surface-subtle, var(--color-palette-f7f7fa));

  iframe {
    width: 100%;
    height: 100%;
    border: none;
  }
}

.pay-summary {
  display: flex;
  gap: 12px;
  margin-bottom: 10px;
  padding: 8px 10px;
  border-radius: 6px;
  background: var(--el-fill-color-lighter);
  font-size: 12px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
}

.panel-col {
  flex-shrink: 0;
  max-height: 68vh;
  overflow: auto;
  padding-left: 16px;
  border-left: 1px solid var(--border-base, var(--color-palette-e7e7ef));
}
</style>
