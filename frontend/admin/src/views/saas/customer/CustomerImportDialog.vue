<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="客户批量导入"
    width="880px"
    :close-on-click-modal="false"
    :close-on-press-escape="!executing"
    :show-close="!executing"
    append-to-body
    @closed="resetState"
  >
    <el-steps :active="step" finish-status="success" align-center class="mb-20px">
      <el-step title="选择文件" />
      <el-step title="预检结果" />
      <el-step title="导入结果" />
    </el-steps>

    <!-- ========== 第一步：选择文件 ========== -->
    <div v-if="step === 0" class="step-body">
      <el-upload
        ref="uploadRef"
        drag
        accept=".csv,.xlsx,.xls"
        :auto-upload="true"
        :show-file-list="false"
        :http-request="handleHttpRequest"
        :disabled="precheckLoading"
        class="import-upload"
      >
        <Icon icon="ep:upload-filled" class="upload-icon" />
        <div class="el-upload__text">将文件拖到此处，或<em>点击选择文件</em></div>
        <template #tip>
          <div class="upload-tip">支持 CSV / Excel，单个文件不超过 20MB</div>
          <div class="upload-tip upload-tip--warn">
            单次最多导入 8000 行，超过请拆成多个文件分批导入
          </div>
        </template>
      </el-upload>

      <div v-if="selectedFile" class="file-card">
        <Icon icon="ep:document" class="file-icon" />
        <div class="file-meta">
          <div class="file-name">{{ selectedFile.name }}</div>
          <div class="file-size">{{ fmtSize(selectedFile.size) }}</div>
        </div>
        <el-button link type="primary" @click="clearFile">重新选择</el-button>
      </div>

      <el-alert
        type="info"
        :closable="false"
        class="mt-16px"
        title="所属门店必须填系统里已存在的门店名称；手机号在同一租户内不能重复，重复的行会被列进失败明细"
        show-icon
      />

      <div class="template-row">
        <el-button link type="primary" :loading="templateLoading" @click="handleDownloadTemplate">
          <Icon icon="ep:download" class="mr-4px" /> 下载 CSV 模板
        </el-button>
        <span class="hint">第一次导入建议先下载模板，按表头填写列名</span>
      </div>
    </div>

    <!-- ========== 第二步：预检结果 ========== -->
    <div v-else-if="step === 1 && precheck" class="step-body">
      <div class="stat-row">
        <div class="stat-card">
          <div class="stat-label">总行数</div>
          <div class="stat-num">{{ precheck.totalRows }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">可导入</div>
          <div class="stat-num is-success">{{ precheck.validRows }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">手机号重复</div>
          <div class="stat-num" :class="precheck.duplicateRows > 0 ? 'is-warning' : ''">
            {{ precheck.duplicateRows }}
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-label">有问题</div>
          <div class="stat-num" :class="precheck.invalidRows > 0 ? 'is-danger' : ''">
            {{ precheck.invalidRows }}
          </div>
        </div>
      </div>

      <div class="block-title">列识别结果</div>
      <div class="tag-group">
        <el-tag
          v-for="c in precheck.recognizedColumns"
          :key="'r-' + c"
          type="success"
          effect="light"
          class="tag-item"
        >
          {{ c }}
        </el-tag>
        <span v-if="!precheck.recognizedColumns?.length" class="hint">没有识别到标准列</span>
      </div>
      <div v-if="precheck.unrecognizedColumns?.length" class="mt-10px">
        <div class="tag-group">
          <el-tag
            v-for="c in precheck.unrecognizedColumns"
            :key="'u-' + c"
            type="info"
            effect="plain"
            class="tag-item"
          >
            {{ c }}
          </el-tag>
        </div>
        <div class="hint mt-6px">这些列不会被导入，如需导入请改名成标准列名</div>
      </div>

      <template v-if="precheck.errors?.length">
        <div class="block-title">
          问题明细
          <span class="hint">（共 {{ precheck.errorCount }} 条）</span>
        </div>
        <el-table :data="precheck.errors" size="small" border max-height="220">
          <el-table-column prop="row" label="行号" width="76" align="center" />
          <el-table-column prop="field" label="字段" width="130" show-overflow-tooltip />
          <el-table-column prop="value" label="原值" min-width="130" show-overflow-tooltip />
          <el-table-column prop="reason" label="原因" min-width="240" show-overflow-tooltip />

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <div v-if="precheck.errorCount > precheck.errors.length" class="hint mt-6px">
          仅显示前 {{ precheck.errors.length }} 条，共 {{ precheck.errorCount }} 条
        </div>
      </template>

      <el-alert
        v-for="(tip, idx) in precheck.tips"
        :key="'t-' + idx"
        type="info"
        :closable="false"
        class="mt-10px"
        :title="tip"
        show-icon
      />

      <div v-if="executing" class="importing">
        <el-progress
          :percentage="100"
          :indeterminate="true"
          :duration="2"
          :show-text="false"
          :stroke-width="10"
        />
        <div class="importing-text">正在导入 {{ precheck.validRows }} 条客户，请勿关闭页面…</div>
      </div>
    </div>

    <!-- ========== 第三步：导入结果 ========== -->
    <div v-else-if="step === 2 && result" class="step-body">
      <div class="stat-row">
        <div class="stat-card">
          <div class="stat-label">成功新增</div>
          <div class="stat-num is-success">{{ result.inserted }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">失败</div>
          <div class="stat-num" :class="result.failed > 0 ? 'is-danger' : ''">
            {{ result.failed }}
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-label">耗时</div>
          <div class="stat-num">{{ fmtCost(result.costMs) }}</div>
        </div>
      </div>

      <template v-if="result.failedDetails?.length">
        <div class="block-title">
          失败明细
          <span class="hint">（共 {{ result.failed }} 行）</span>
        </div>
        <el-table :data="result.failedDetails" size="small" border max-height="240">
          <el-table-column prop="row" label="行号" width="76" align="center" />
          <el-table-column prop="reason" label="原因" min-width="300" show-overflow-tooltip />

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <div v-if="result.failed > result.failedDetails.length" class="hint mt-6px">
          仅显示前 {{ result.failedDetails.length }} 条，共 {{ result.failed }} 条
        </div>
      </template>

      <el-alert
        v-for="(tip, idx) in result.tips"
        :key="'rt-' + idx"
        type="info"
        :closable="false"
        class="mt-10px"
        :title="tip"
        show-icon
      />
    </div>

    <template #footer>
      <div class="dialog-footer">
        <template v-if="step === 0">
          <el-button :disabled="precheckLoading" @click="dialogVisible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="precheckLoading"
            :disabled="!selectedFile"
            @click="handlePrecheck"
          >
            下一步
          </el-button>
        </template>
        <template v-else-if="step === 1">
          <el-button :disabled="executing" @click="step = 0">上一步</el-button>
          <el-button
            type="primary"
            :loading="executing"
            :disabled="!precheck || !precheck.validRows"
            @click="handleExecute"
          >
            开始导入（{{ precheck?.validRows || 0 }} 条）
          </el-button>
        </template>
        <template v-else>
          <el-button :disabled="executing" @click="handleRestart">再导一份</el-button>
          <el-button type="primary" @click="dialogVisible = false">完成</el-button>
        </template>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import type { UploadRequestOptions } from 'element-plus'
import {
  downloadCustomerImportTemplate,
  precheckCustomerImport,
  executeCustomerImport
} from '@/api/saas/customer'
import type { CustomerImportPrecheckVO, CustomerImportResultVO } from '@/api/saas/customer'

defineOptions({ name: 'CustomerImportDialog' })

const emit = defineEmits(['success'])
const message = useMessage()

/** 单文件 20MB 上限；后端另有 8000 行限制，前端不预判行数（数行要整份读一遍） */
const MAX_SIZE = 20 * 1024 * 1024
const LARGE_SIZE = 5 * 1024 * 1024
const ALLOW_EXT = ['csv', 'xlsx', 'xls']

const dialogVisible = ref(false)
/** 0 选择文件 / 1 预检结果 / 2 导入结果 */
const step = ref(0)
const uploadRef = ref()
const selectedFile = ref<File | null>(null)
const precheck = ref<CustomerImportPrecheckVO | null>(null)
const result = ref<CustomerImportResultVO | null>(null)
const precheckLoading = ref(false)
const executing = ref(false)
const templateLoading = ref(false)

const fmtSize = (size: number) => {
  if (size < 1024) return size + ' B'
  if (size < 1024 * 1024) return (size / 1024).toFixed(1) + ' KB'
  return (size / 1024 / 1024).toFixed(1) + ' MB'
}

/** 1200 → 1.2 秒 */
const fmtCost = (costMs: number) => (Number(costMs || 0) / 1000).toFixed(1) + ' 秒'

/** 自定义上传：只做本地校验并记录文件，不发请求（预检要点「下一步」才发） */
const handleHttpRequest = async (options: UploadRequestOptions) => {
  const file = options.file as File
  const ext = (file.name.split('.').pop() || '').toLowerCase()
  if (!ALLOW_EXT.includes(ext)) {
    message.error('只支持 CSV / Excel 文件（.csv / .xlsx / .xls）')
    return
  }
  if (file.size > MAX_SIZE) {
    message.error('文件不能超过 20MB')
    return
  }
  if (file.size > LARGE_SIZE) {
    message.warning('文件较大，预检可能需要几秒')
  }
  selectedFile.value = file
  precheck.value = null
  result.value = null
}

const clearFile = () => {
  selectedFile.value = null
  precheck.value = null
  uploadRef.value?.clearFiles()
}

/** 模板下载：接口返回 blob，手动触发下载（后端文件名是中文，这里也写中文） */
const handleDownloadTemplate = async () => {
  templateLoading.value = true
  try {
    const blob: any = await downloadCustomerImportTemplate()
    const url = URL.createObjectURL(new Blob([blob], { type: 'text/csv;charset=utf-8' }))
    const link = document.createElement('a')
    link.href = url
    link.download = '客户导入模板.csv'
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    message.error('模板下载失败，请稍后重试')
  } finally {
    templateLoading.value = false
  }
}

const handlePrecheck = async () => {
  if (!selectedFile.value) {
    message.warning('请先选择文件')
    return
  }
  precheckLoading.value = true
  try {
    precheck.value = await precheckCustomerImport(selectedFile.value)
    step.value = 1
  } catch (e: any) {
    // 业务错误响应拦截器已弹通知，这里只兜底非业务错误
    if (typeof e === 'string' && e !== 'error') message.error(e)
  } finally {
    precheckLoading.value = false
  }
}

const handleExecute = async () => {
  if (!selectedFile.value || !precheck.value?.validRows) return
  executing.value = true
  try {
    result.value = await executeCustomerImport(selectedFile.value)
    step.value = 2
    emit('success')
  } catch (e: any) {
    // 执行失败留在预检页，方便用户改文件重试
    if (typeof e === 'string' && e !== 'error') message.error(e)
  } finally {
    executing.value = false
  }
}

const handleRestart = () => {
  resetState()
}

const resetState = () => {
  step.value = 0
  selectedFile.value = null
  precheck.value = null
  result.value = null
  precheckLoading.value = false
  executing.value = false
  templateLoading.value = false
  uploadRef.value?.clearFiles()
}

const open = () => {
  resetState()
  dialogVisible.value = true
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.step-body {
  max-height: 58vh;
  overflow-y: auto;
  padding-right: 4px;
}

.import-upload {
  :deep(.el-upload-dragger) {
    padding: 24px 24px;
    border-radius: 8px;
  }
}

.upload-icon {
  font-size: 44px;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.upload-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 8px;
}

/* 8000 行上限：不注意这个提示会反复失败，给足视觉重量 */
.upload-tip--warn {
  color: var(--el-color-warning, var(--color-palette-e6a23c));
  font-weight: 500;
}

.file-card {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
  padding: 12px 16px;
  border: 1px solid var(--color-palette-e6e6f0);
  border-radius: 8px;
  background: var(--surface-subtle);
}

.file-icon {
  font-size: 20px;
  color: var(--color-palette-5b6ef5);
}

.file-meta {
  flex: 1;
  min-width: 0;
}

.file-name {
  font-size: 13px;
  color: var(--text-primary, var(--color-palette-17407f));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-size {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.template-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
}

.stat-row {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

.stat-card {
  flex: 1;
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px solid var(--color-palette-ececf4);
}

.stat-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat-num {
  font-size: 24px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;

  &.is-success {
    color: var(--success-text);
  }
  &.is-warning {
    color: var(--warning-text);
  }
  &.is-danger {
    color: var(--danger-text);
  }
}

.block-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin: 16px 0 12px;

  .hint {
    font-weight: 400;
  }
}

.tag-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.tag-item {
  margin: 0;
}

.hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.mt-6px {
  margin-top: 8px;
}
.mt-10px {
  margin-top: 12px;
}
.mt-16px {
  margin-top: 16px;
}

.importing {
  padding: 24px 24px 8px;
  text-align: center;
}

.importing-text {
  margin-top: 16px;
  font-size: 14px;
  color: var(--text-primary, var(--color-palette-17407f));
}
</style>
