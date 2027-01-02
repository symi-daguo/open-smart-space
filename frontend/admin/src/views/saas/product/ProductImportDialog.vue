<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="产品批量导入"
    width="880px"
    :close-on-click-modal="false"
    :close-on-press-escape="step !== 2"
    :show-close="step !== 2"
    append-to-body
    @closed="resetState"
  >
    <el-steps :active="step" finish-status="success" align-center class="mb-20px">
      <el-step title="上传文件" />
      <el-step title="数据预检" />
      <el-step title="正在导入" />
      <el-step title="导入完成" />
    </el-steps>

    <!-- ========== 第一步：上传 ========== -->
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
            单次最多导入 10000 行。超过请拆成多个文件分批导入（后端限制，不是前端限制）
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
        title="图片请填 URL（如 https://example.com/a.jpg），不要嵌入图片文件，否则数据包会很大"
        show-icon
      />

      <!-- 合并重复行：默认关闭，只有「一个产品多张图各占一行」的导出文件才需要勾 -->
      <div class="merge-option">
        <el-checkbox v-model="mergeDuplicateRows">
          合并重复行（同一产品有多行时合成一条）
        </el-checkbox>
        <div class="hint">
          适合「一个产品多张图各占一行」的导出文件。勾选后同条码/型号/名称的行会合并成一条，图片取并集，
          其余字段以最后一行为准。一个产品一行的文件不要勾。
        </div>
      </div>

      <div class="template-row">
        <el-button link type="primary" :loading="templateLoading" @click="handleDownloadTemplate">
          <Icon icon="ep:download" class="mr-4px" /> 下载 CSV 模板
        </el-button>
        <span class="hint">第一次导入建议先下载模板，按表头填写列名</span>
      </div>
    </div>

    <!-- ========== 第二步：预检 ========== -->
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
          <div class="stat-label">有问题</div>
          <div class="stat-num" :class="precheck.invalidRows > 0 ? 'is-warning' : ''">
            {{ precheck.invalidRows }}
          </div>
        </div>
      </div>

      <!-- 合并结果：勾错了能一眼看出来（比如本来就一个产品一行，却少了行数） -->
      <el-alert
        v-if="precheck.mergedRows && precheck.mergedRows > 0"
        type="warning"
        :closable="false"
        class="mt-16px"
        show-icon
        :title="`已合并重复行：${precheck.totalRows} 行 → ${precheck.totalRows - precheck.mergedRows} 条产品（减少 ${precheck.mergedRows} 行）`"
      />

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
          错误明细
          <span class="hint">（共 {{ precheck.errorCount }} 条）</span>
        </div>
        <el-table :data="precheck.errors.slice(0, 100)" size="small" border max-height="240">
          <el-table-column prop="row" label="行号" width="80" align="center" />
          <el-table-column prop="field" label="字段" width="140" show-overflow-tooltip />
          <el-table-column prop="value" label="原值" min-width="140" show-overflow-tooltip />
          <el-table-column prop="reason" label="原因" min-width="200" show-overflow-tooltip />

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <div v-if="precheck.errorCount > 100" class="hint mt-6px">
          仅显示前 100 条，共 {{ precheck.errorCount }} 条
        </div>
      </template>

      <el-collapse v-if="precheck.sampleRows?.length" class="mt-16px sample-collapse">
        <el-collapse-item title="样例数据（前 3 行，确认列映射是否正确）" name="sample">
          <el-table :data="precheck.sampleRows.slice(0, 3)" size="small" border>
            <el-table-column
              v-for="col in sampleColumns"
              :key="col"
              :prop="col"
              :label="col"
              min-width="120"
              show-overflow-tooltip
            />

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </el-collapse-item>
      </el-collapse>
    </div>

    <!-- ========== 第三步：导入中 ========== -->
    <div v-else-if="step === 2" class="step-body importing">
      <el-progress
        :percentage="100"
        :indeterminate="true"
        :duration="2"
        :show-text="false"
        :stroke-width="10"
      />
      <div class="importing-text">正在导入 {{ precheck?.validRows || 0 }} 条数据，预计 5-10 秒…</div>
      <div class="hint">请不要关闭页面或重复提交</div>
    </div>

    <!-- ========== 第四步：完成 ========== -->
    <div v-else-if="step === 3 && result" class="step-body">
      <div class="stat-row">
        <div class="stat-card">
          <div class="stat-label">新增</div>
          <div class="stat-num is-success">{{ result.inserted }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">更新</div>
          <div class="stat-num">{{ result.updated }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">失败</div>
          <div class="stat-num" :class="result.failed > 0 ? 'is-danger' : ''">{{ result.failed }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">耗时</div>
          <div class="stat-num">{{ fmtCost(result.costMs) }}</div>
        </div>
      </div>

      <div v-if="result.skipped > 0" class="hint mt-8px">另有 {{ result.skipped }} 条被跳过</div>
      <div v-if="result.mergedRows && result.mergedRows > 0" class="hint mt-8px">
        已合并重复行：减少 {{ result.mergedRows }} 行（同一产品的多行合成了一条）
      </div>

      <el-collapse v-if="result.failedDetails?.length" class="mt-16px">
        <el-collapse-item :title="`失败明细（${result.failed} 条）`" name="failed">
          <el-table :data="result.failedDetails.slice(0, 100)" size="small" border max-height="240">
            <el-table-column prop="row" label="行号" width="80" align="center" />
            <el-table-column prop="reason" label="原因" min-width="240" show-overflow-tooltip />

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <div v-if="result.failedDetails.length > 100" class="hint mt-6px">
            仅显示前 100 条，共 {{ result.failedDetails.length }} 条
          </div>
        </el-collapse-item>
      </el-collapse>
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
          <el-button :disabled="precheckLoading || executeLoading" @click="step = 0">上一步</el-button>
          <el-button
            type="primary"
            :loading="executeLoading"
            :disabled="!precheck || !precheck.validRows"
            @click="handleExecute"
          >
            开始导入（{{ precheck?.validRows || 0 }} 条）
          </el-button>
        </template>
        <template v-else-if="step === 2">
          <el-button type="primary" disabled>导入中，请稍候</el-button>
        </template>
        <template v-else>
          <el-button :disabled="executeLoading" @click="handleRestart">再导一个</el-button>
          <el-button type="primary" @click="handleFinish">完成</el-button>
        </template>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import type { UploadRequestOptions } from 'element-plus'
import {
  downloadProductImportTemplate,
  precheckProductImport,
  executeProductImport
} from '@/api/saas/product'
import type { ProductImportPrecheckVO, ProductImportResultVO } from '@/api/saas/product'

defineOptions({ name: 'ProductImportDialog' })

const emit = defineEmits(['success'])
const message = useMessage()

/** 单文件 20MB 上限；超过 5MB 提前提示预检会慢 */
const MAX_SIZE = 20 * 1024 * 1024
const LARGE_SIZE = 5 * 1024 * 1024
const ALLOW_EXT = ['csv', 'xlsx', 'xls']

const dialogVisible = ref(false)
const step = ref(0) // 0 上传 / 1 预检 / 2 导入中 / 3 完成
const uploadRef = ref()
const selectedFile = ref<File | null>(null)
const precheck = ref<ProductImportPrecheckVO | null>(null)
const result = ref<ProductImportResultVO | null>(null)
const precheckLoading = ref(false)
const executeLoading = ref(false)
const templateLoading = ref(false)
/** 合并重复行：默认关闭。一个产品一行的文件勾了会误合并，所以不记忆、每次重开都重置 */
const mergeDuplicateRows = ref(false)

const sampleColumns = computed(() => Object.keys(precheck.value?.sampleRows?.[0] || {}))

const fmtSize = (size: number) => {
  if (size < 1024) return size + ' B'
  if (size < 1024 * 1024) return (size / 1024).toFixed(1) + ' KB'
  return (size / 1024 / 1024).toFixed(1) + ' MB'
}

/** 8200 → 8.2 秒 */
const fmtCost = (costMs: number) => (Number(costMs || 0) / 1000).toFixed(1) + ' 秒'

/** 用自定义上传接管文件，不发默认请求：只做校验并记录文件 */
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

/** 模板下载：接口返回 blob，手动触发下载 */
const handleDownloadTemplate = async () => {
  templateLoading.value = true
  try {
    const blob: any = await downloadProductImportTemplate()
    const url = URL.createObjectURL(new Blob([blob], { type: 'text/csv;charset=utf-8' }))
    const link = document.createElement('a')
    link.href = url
    link.download = '产品导入模板.csv'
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
    precheck.value = await precheckProductImport(selectedFile.value, mergeDuplicateRows.value)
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
  step.value = 2
  executeLoading.value = true
  try {
    result.value = await executeProductImport(selectedFile.value, true, mergeDuplicateRows.value)
    step.value = 3
    emit('success')
  } catch (e: any) {
    // 导入失败回退到预检页，方便用户改文件重试
    step.value = 1
    if (typeof e === 'string' && e !== 'error') message.error(e)
  } finally {
    executeLoading.value = false
  }
}

const handleRestart = () => {
  resetState()
}

const handleFinish = () => {
  dialogVisible.value = false
}

const resetState = () => {
  step.value = 0
  selectedFile.value = null
  precheck.value = null
  result.value = null
  precheckLoading.value = false
  executeLoading.value = false
  templateLoading.value = false
  mergeDuplicateRows.value = false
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

/* 10000 行上限：客户导一万多条时不看这个提示会反复失败，所以给足视觉重量 */
.upload-tip--warn {
  color: var(--el-color-warning, var(--color-palette-e6a23c));
  font-weight: 500;
}

/* 合并重复行：开关 + 说明，说明要够醒目，勾错了会误合并两个不同产品 */
.merge-option {
  margin-top: 16px;
  padding: 12px 16px;
  border: 1px dashed var(--color-palette-e0dff2);
  border-radius: 8px;
  background: var(--surface-subtle);

  .hint {
    margin-top: 4px;
    padding-left: 24px;
    font-size: 12px;
    line-height: 1.6;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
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
.mt-8px {
  margin-top: 8px;
}
.mt-10px {
  margin-top: 12px;
}
.mt-16px {
  margin-top: 16px;
}

.importing {
  padding: 32px 24px;
  text-align: center;
}

.importing-text {
  margin-top: 16px;
  font-size: 14px;
  color: var(--text-primary, var(--color-palette-17407f));
}

.sample-collapse {
  :deep(.el-collapse-item__header) {
    font-size: 13px;
  }
}
</style>
