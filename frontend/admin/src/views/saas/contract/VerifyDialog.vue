<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="合同验真"
    width="620px"
    :close-on-click-modal="false"
    append-to-body
    @closed="onClosed"
  >
    <el-tabs v-model="tab">
      <el-tab-pane label="按合同编号" name="no">
        <el-form label-width="88px" @submit.prevent>
          <el-form-item label="合同编号">
            <el-input
              v-model="contractNo"
              placeholder="例如 HTyyyyMMdd0001"
              clearable
              @keyup.enter="doVerify"
            />
          </el-form-item>
        </el-form>
        <div class="actions">
          <el-button type="primary" :loading="verifying" :disabled="verifying" @click="doVerify">
            验真
          </el-button>
        </div>

        <div v-if="result" class="result" :class="resultStatus">
          <div class="result-head">
            <Icon :icon="resultIcon" :size="20" />
            <span>{{ resultText }}</span>
          </div>
          <div v-if="result.exists" class="result-body">
            <div class="row"><span>合同标题</span><b>{{ result.title || '—' }}</b></div>
            <div class="row"><span>签署时间</span><b>{{ result.signTime || '未签署' }}</b></div>
            <div class="row">
              <span>内容哈希</span>
              <b class="hash">{{ result.contentHash || '—' }}</b>
              <el-button v-if="result.contentHash" link type="primary" @click="copyHash">
                复制
              </el-button>
            </div>
            <div v-if="result.actualHash" class="row">
              <span>实际哈希</span>
              <b class="hash">{{ result.actualHash }}</b>
            </div>
            <div v-if="result.remark" class="row"><span>说明</span><b>{{ result.remark }}</b></div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="按 PDF 文件" name="file">
        <el-upload
          drag
          :auto-upload="false"
          :show-file-list="false"
          accept="application/pdf"
          :on-change="handleFileChange"
        >
          <Icon icon="ep:upload-filled" :size="28" class="upload-icon" />
          <div class="upload-text">把合同 PDF 拖到这里，或点击选择</div>
        </el-upload>

        <div v-if="fileName" class="file-info">
          <div class="row"><span>文件</span><b>{{ fileName }}</b></div>
          <div class="row">
            <span>SHA-256</span>
            <b class="hash">{{ fileHash || (hashing ? '计算中…' : '—') }}</b>
            <el-button v-if="fileHash" link type="primary" @click="copyFileHash">复制</el-button>
          </div>
        </div>

        <el-alert type="info" :closable="false" show-icon class="file-alert">
          <template #title>
            这里算的是文件字节的 SHA-256。把它与列表里该合同的 content_hash 对比：
            一致说明文件没动过；不一致则文件被改过，或后端哈希算的是合同内容而不是文件。
            后端未提供文件比对接口，这一步是「自己比对」，不做自动判定。
          </template>
        </el-alert>
      </el-tab-pane>
    </el-tabs>

    <template #footer>
      <el-button @click="dialogVisible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { UploadFile } from 'element-plus'
import { verifyContract, type ContractVerifyVO } from '@/api/saas/contract'
import { copyText } from './shared'

defineOptions({ name: 'ContractVerifyDialog' })

const message = useMessage()

const dialogVisible = ref(false)
const tab = ref<'no' | 'file'>('no')
const contractNo = ref('')
const verifying = ref(false)
const result = ref<ContractVerifyVO | null>(null)

const fileName = ref('')
const fileHash = ref('')
const hashing = ref(false)

const resultStatus = computed(() => {
  if (!result.value) return ''
  if (!result.value.exists) return 'is-none'
  return result.value.match ? 'is-ok' : 'is-bad'
})

const resultIcon = computed(() => {
  if (!result.value) return 'ep:info-filled'
  if (!result.value.exists) return 'ep:warning-filled'
  return result.value.match ? 'ep:success-filled' : 'ep:circle-close-filled'
})

const resultText = computed(() => {
  if (!result.value) return ''
  if (!result.value.exists) return '未找到该合同编号'
  return result.value.match ? '一致：合同内容未被篡改' : '不一致：合同内容已被篡改'
})

const doVerify = async () => {
  const no = contractNo.value.trim()
  if (!no) {
    message.warning('请输入合同编号')
    return
  }
  verifying.value = true
  result.value = null
  try {
    result.value = await verifyContract(no)
  } finally {
    verifying.value = false
  }
}

const copyHash = async () => {
  if (!result.value?.contentHash) return
  const ok = await copyText(result.value.contentHash)
  ok ? message.success('哈希已复制') : message.error('复制失败，请手动选择')
}

const copyFileHash = async () => {
  const ok = await copyText(fileHash.value)
  ok ? message.success('哈希已复制') : message.error('复制失败，请手动选择')
}

const toHex = (buffer: ArrayBuffer) =>
  Array.from(new Uint8Array(buffer))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('')

const handleFileChange = async (file: UploadFile) => {
  const raw = file.raw
  if (!raw) return
  fileName.value = raw.name
  fileHash.value = ''
  if (typeof crypto === 'undefined' || !crypto.subtle) {
    message.warning('当前环境不支持本地哈希计算（需 https 或 localhost）')
    return
  }
  hashing.value = true
  try {
    const buffer = await raw.arrayBuffer()
    fileHash.value = toHex(await crypto.subtle.digest('SHA-256', buffer))
  } finally {
    hashing.value = false
  }
}

const open = () => {
  dialogVisible.value = true
  tab.value = 'no'
  contractNo.value = ''
  result.value = null
  fileName.value = ''
  fileHash.value = ''
}

const onClosed = () => {
  result.value = null
  fileName.value = ''
  fileHash.value = ''
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.actions {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 12px;
}

.result {
  padding: 12px 16px;
  border-radius: 8px;
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  background: var(--surface-subtle, var(--color-palette-f7f7fa));

  &.is-ok {
    border-color: var(--color-palette-a7e8c4);
    background: var(--state-success-bg);
  }

  &.is-bad {
    border-color: var(--color-palette-f5b5b5);
    background: var(--state-danger-bg);
  }

  &.is-none {
    border-color: var(--color-palette-e7d5a7);
    background: var(--state-warning-bg);
  }
}

.result-head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
}

.is-ok .result-head {
  color: var(--color-palette-0f9d58);
}

.is-bad .result-head {
  color: var(--color-palette-d93025);
}

.is-none .result-head {
  color: var(--color-palette-b45309);
}

.result-body {
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  line-height: 1.6;

  > span {
    width: 60px;
    flex-shrink: 0;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  > b {
    min-width: 0;
    font-weight: 500;
    color: var(--text-primary, var(--color-palette-17407f));
  }
}

.hash {
  word-break: break-all;
  font-family: var(--el-font-family-mono, monospace);
}

.upload-icon {
  color: var(--text-placeholder, var(--color-palette-a8a8b8));
}

.upload-text {
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.file-info {
  margin-top: 12px;
  padding: 12px 12px;
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  border-radius: 8px;
  background: var(--surface-subtle, var(--color-palette-f7f7fa));
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.file-alert {
  margin-top: 12px;

  :deep(.el-alert__title) {
    font-size: 12px;
    line-height: 1.7;
  }
}
</style>
