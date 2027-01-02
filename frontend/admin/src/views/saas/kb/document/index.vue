<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="kb-doc">
    <!-- 检索模式横幅：embedding 未就绪 → 关键词模式；已就绪但有旧文档未重建 → 提示重建 -->
    <el-alert
      v-if="!embeddingReady"
      type="warning"
      :closable="false"
      show-icon
      class="kb-mode-alert"
    >
      <template #title>
        当前为关键词检索模式：未配置或未启用 embedding 服务，语义检索未启用；上传文档仍可正常解析、切片并用于关键词问答，前往『知识库设置』配置后可为文档『重建』以启用语义检索。
      </template>
    </el-alert>
    <el-alert
      v-else-if="hasNeedsRebuild"
      type="info"
      :closable="false"
      show-icon
      class="kb-mode-alert"
    >
      <template #title>
        检测到部分文档为关键词索引，点击对应文档『重建』可启用语义检索。
      </template>
    </el-alert>

    <!-- 上传区：拖拽为主，导入/导出放同一排，避免散落 -->
    <ContentWrap>
      <el-upload
        ref="uploadRef"
        drag
        multiple
        accept=".pdf,.docx,.doc,.txt,.md"
        :auto-upload="true"
        :show-file-list="false"
        :http-request="handleUpload"
        :disabled="uploading"
        class="kb-upload"
        v-hasPermi="['saas:kb:doc:upload']"
      >
        <Icon icon="ep:upload-filled" class="kb-upload-icon" />
        <div class="el-upload__text">将文件拖到此处，或<em>点击选择文件</em></div>
        <template #tip>
          <div class="kb-upload-tip">
            支持 PDF / Word / TXT / Markdown，单个文件建议不超过 50MB。
            上传后会在后台解析并向量化，稍等几秒刷新即可看到「就绪」。
          </div>
        </template>
      </el-upload>

      <div class="kb-toolbar">
        <el-upload
          :auto-upload="true"
          :show-file-list="false"
          accept=".jsonl,.ndjson,.json,.txt"
          :http-request="handleImport"
          :disabled="importing"
          v-hasPermi="['saas:kb:doc:upload']"
        >
          <el-button :loading="importing">
            <Icon icon="ep:document-add" class="mr-4px" /> 导入（JSONL）
          </el-button>
        </el-upload>
        <el-button :loading="exporting" @click="handleExport" v-hasPermi="['saas:kb:doc:query']">
          <Icon icon="ep:download" class="mr-4px" /> 导出
        </el-button>
        <span class="kb-toolbar-tip">导入 = 迁移别处的文档元数据；导出 = 拿走 ndjson 备份</span>
      </div>
    </ContentWrap>

    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="文件名">
          <el-input
            v-model="queryParams.name"
            placeholder="按文件名搜索"
            clearable
            class="!w-220px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-150px">
            <el-option
              v-for="(v, k) in KB_DOC_STATUS"
              :key="k"
              :label="v.label"
              :value="Number(k)"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="kb-list-head">
        <span>共 {{ total }} 份文档</span>
        <span v-if="polling" class="kb-polling">
          <Icon icon="ep:loading" class="is-loading mr-4px" /> 有文档正在解析，列表每 3 秒自动刷新
        </span>
      </div>

      <el-table v-loading="loading" :data="list" row-key="id" border>
        <el-table-column label="文件名" min-width="240" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.name }}</span>
            <el-tooltip
              v-if="row.needsRebuild"
              content="已配置 embedding，但该文档分块缺少向量，点击操作列『重建索引』可启用语义检索"
              placement="top"
            >
              <el-tag type="warning" size="small" class="kb-rebuild-tag">需重建</el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="类型" prop="fileType" width="80">
          <template #default="{ row }">
            <span class="kb-ext">{{ (row.fileType || '').toUpperCase() || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="大小" width="100" align="right">
          <template #default="{ row }">
            <span class="tabular-nums">{{
              row.fileSize ? formatFileSize(row.fileSize) : '-'
            }}</span>
          </template>
        </el-table-column>
        <el-table-column label="页数" width="80" align="right">
          <template #default="{ row }">
            <span class="tabular-nums">{{ row.pageCount ?? '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="字符数" width="110" align="right">
          <template #default="{ row }">
            <span class="tabular-nums">{{
              row.charCount != null ? formatCount(row.charCount) : '-'
            }}</span>
          </template>
        </el-table-column>
        <el-table-column label="分块数" width="90" align="right">
          <template #default="{ row }">
            <span class="tabular-nums">{{ formatCount(row.chunkCount ?? 0) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <!-- 失败/扫描件的原因挂在标签上：表格里塞长文本会撑破列宽 -->
            <el-tooltip
              v-if="row.errorMsg && (row.status === 4 || row.status === 5)"
              :content="row.errorMsg"
              placement="top"
            >
              <el-tag :type="docStatus(row.status).type" size="small" class="kb-status-tag">
                {{ row.statusLabel || docStatus(row.status).label }}
              </el-tag>
            </el-tooltip>
            <el-tag v-else :type="docStatus(row.status).type" size="small">
              {{ row.statusLabel || docStatus(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="上传时间" width="150">
          <template #default="{ row }">
            {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :loading="rebuildingId === row.id"
              :disabled="row.status === 1 || row.status === 2"
              @click="onRebuild(row)"
              v-hasPermi="['saas:kb:doc:rebuild']"
            >
              重建索引
            </el-button>
            <el-button
              link
              type="danger"
              @click="onDelete(row)"
              v-hasPermi="['saas:kb:doc:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="() => getList()"
      />
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'SaasKbDocument' })

import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { ContentWrap } from '@/components/ContentWrap'
import { formatCount } from '@/utils/format'
import { formatDate } from '@/utils/formatTime'
import { formatFileSize } from '@/utils/file'
import {
  deleteKbDoc,
  exportKbDoc,
  getKbDocPage,
  getKbEmbedding,
  importKbDoc,
  rebuildKbDoc,
  uploadKbDoc,
  KB_DOC_STATUS,
  KB_DOC_PENDING_STATUS,
  type KbDocumentVO
} from '@/api/saas/kb'

/** 单文件 50MB：超过这个体积解析会很慢，前端先拦一下省得白等 */
const MAX_SIZE = 50 * 1024 * 1024
/** 允许的后缀（与 accept 保持一致，防止有人拖入不支持的类型） */
const ALLOW_EXT = ['pdf', 'docx', 'doc', 'txt', 'md']
/** 轮询间隔：解析一份 PDF 通常几秒，3 秒能跟得上又不至于打爆后端 */
const POLL_INTERVAL = 3000

const loading = ref(false)
const uploading = ref(false)
const importing = ref(false)
const exporting = ref(false)
const rebuildingId = ref<string | number | null>(null)
const list = ref<KbDocumentVO[]>([])
const total = ref(0)
const uploadRef = ref()

/** embedding 是否就绪：后端默认配置 ready=false；拉取失败按 false 兜底，不阻塞页面 */
const embeddingReady = ref(false)
/** 当前列表里是否存在缺向量、需重建的文档 */
const hasNeedsRebuild = computed(() => list.value.some((d) => d.needsRebuild))

async function loadEmbeddingReady() {
  try {
    const data: any = await getKbEmbedding()
    embeddingReady.value = data?.ready === true
  } catch {
    // 配置接口不可用时按关键词模式兜底，不报错、不影响上传与列表
    embeddingReady.value = false
  }
}

const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  name: '',
  status: undefined as number | undefined
})

/** 轮询定时器：必须存引用，onUnmounted 里清，否则来回切页面会不断叠加 */
let pollTimer: ReturnType<typeof setInterval> | null = null
/** 当前是否在轮询（模板里给个提示，别让用户以为列表卡住） */
const polling = ref(false)

const docStatus = (status?: number) =>
  KB_DOC_STATUS[(status ?? 0) as keyof typeof KB_DOC_STATUS] || {
    label: '未知',
    type: 'info' as const
  }

/**
 * 拉列表
 *
 * silent = 轮询时用：不显示整页 loading，避免表格每 3 秒闪一下。
 */
async function getList(silent = false) {
  if (!silent) loading.value = true
  try {
    const data: any = await getKbDocPage({
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
      name: queryParams.name || undefined,
      status: queryParams.status
    })
    list.value = data?.list || []
    total.value = data?.total || 0
    syncPolling()
  } finally {
    if (!silent) loading.value = false
  }
}

/** 有「待解析/解析中/向量化中」就开轮询，全终态就停 */
function syncPolling() {
  const hasPending = list.value.some((d) => KB_DOC_PENDING_STATUS.includes(d.status ?? 0))
  if (hasPending) startPolling()
  else stopPolling()
}

function startPolling() {
  polling.value = true
  if (pollTimer) return
  pollTimer = setInterval(() => {
    getList(true)
  }, POLL_INTERVAL)
}

function stopPolling() {
  polling.value = false
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function handleQuery() {
  queryParams.pageNo = 1
  getList()
}

function resetQuery() {
  queryParams.name = ''
  queryParams.status = undefined
  queryParams.pageNo = 1
  getList()
}

/** 接管 el-upload 的默认请求：校验后走自己的上传接口 */
async function handleUpload(options: UploadRequestOptions) {
  const file = options.file as File
  const ext = (file.name.split('.').pop() || '').toLowerCase()
  if (!ALLOW_EXT.includes(ext)) {
    ElMessage.error('只支持 PDF / DOCX / DOC / TXT / MD 文件')
    return
  }
  if (file.size > MAX_SIZE) {
    ElMessage.error('文件不能超过 50MB')
    return
  }
  uploading.value = true
  try {
    await uploadKbDoc(file)
    ElMessage.success(`「${file.name}」已上传，正在后台解析，稍等几秒刷新`)
    queryParams.pageNo = 1
    getList()
  } catch (e: any) {
    // 业务错误拦截器已弹通知，这里只兜底非业务错误
    if (typeof e === 'string' && e !== 'error') ElMessage.error(e)
  } finally {
    uploading.value = false
    uploadRef.value?.clearFiles()
  }
}

async function handleImport(options: UploadRequestOptions) {
  const file = options.file as File
  importing.value = true
  try {
    const res = await importKbDoc(file)
    const lines = [
      `共 ${res?.total ?? 0} 条`,
      `导入 ${res?.imported ?? 0} 条，跳过 ${res?.skipped ?? 0} 条，失败 ${res?.failed ?? 0} 条`
    ]
    if (res?.messages?.length) {
      lines.push('', ...res.messages.slice(0, 10))
    }
    ElMessageBox.alert(lines.join('\n'), '导入结果', {
      confirmButtonText: '知道了',
      customStyle: { whiteSpace: 'pre-line' }
    })
    getList()
  } catch (e: any) {
    if (typeof e === 'string' && e !== 'error') ElMessage.error(e)
  } finally {
    importing.value = false
  }
}

async function handleExport() {
  exporting.value = true
  try {
    const blob: any = await exportKbDoc()
    const url = URL.createObjectURL(new Blob([blob], { type: 'application/x-ndjson' }))
    const link = document.createElement('a')
    link.href = url
    link.download = `知识库文档-${formatDate(new Date(), 'YYYYMMDDHHmm')}.ndjson`
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    ElMessage.error('导出失败，请稍后重试')
  } finally {
    exporting.value = false
  }
}

async function onRebuild(row: KbDocumentVO) {
  await ElMessageBox.confirm(`重新生成「${row.name}」的分块与向量？`, '重建索引', {
    type: 'warning',
    confirmButtonText: '开始重建'
  })
  rebuildingId.value = row.id!
  try {
    await rebuildKbDoc(row.id!)
    ElMessage.success('已提交重建，后台处理中')
    getList()
  } finally {
    rebuildingId.value = null
  }
}

async function onDelete(row: KbDocumentVO) {
  await ElMessageBox.confirm(`确认删除「${row.name}」及其分块？删除后不可恢复。`, '提示', {
    type: 'warning'
  })
  await deleteKbDoc(row.id!)
  ElMessage.success('已删除')
  // 删掉最后一页最后一条时回退一页，避免停在空白页
  if (list.value.length === 1 && queryParams.pageNo > 1) queryParams.pageNo--
  getList()
}

onMounted(() => {
  getList()
  loadEmbeddingReady()
})

// 必须清定时器：keep-alive 下切走页面组件不销毁，定时器会一直跑
onUnmounted(() => {
  stopPolling()
})
</script>

<style lang="scss" scoped>
.kb-doc {
  padding: 8px;
}

.kb-mode-alert {
  margin-bottom: 12px;
}

.kb-rebuild-tag {
  margin-left: 6px;
}

.kb-upload {
  :deep(.el-upload-dragger) {
    padding: 20px 24px;
    border-radius: 8px;
  }
}

.kb-upload-icon {
  margin-bottom: 6px;
  font-size: 40px;
  color: var(--text-placeholder, var(--color-palette-a8a8b8));
}

.kb-upload-tip {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.kb-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
  flex-wrap: wrap;
}

.kb-toolbar-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.kb-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.kb-polling {
  display: inline-flex;
  align-items: center;
  color: var(--accent-text, var(--color-palette-2157ac));
}

.kb-ext {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
}

.kb-status-tag {
  cursor: help;
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
