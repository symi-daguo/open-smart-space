<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="contract-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="关键字">
          <el-input
            v-model="queryParams.keyword"
            placeholder="合同编号 / 标题 / 客户"
            clearable
            class="!w-240px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option
              v-for="(v, k) in CONTRACT_STATUS"
              :key="k"
              :label="v.label"
              :value="Number(k)"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" />搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" />重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm('create')"
            v-hasPermi="['saas:contract:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" />新建合同
          </el-button>
          <el-button plain @click="verifyRef.open()" v-hasPermi="['saas:contract:verify']">
            <Icon icon="ep:stamp" class="mr-5px" />合同验真
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="合同" min-width="240">
          <template #default="{ row }">
            <div class="cell-main">{{ row.title }}</div>
            <div class="cell-sub">{{ row.contractNo || '编号待生成' }}</div>
          </template>
        </el-table-column>

        <el-table-column label="客户" width="130">
          <template #default="{ row }">{{ row.customerName || '—' }}</template>
        </el-table-column>

        <el-table-column label="项目" width="150">
          <template #default="{ row }">
            <span class="ellipsis">{{ row.projectName || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="合同额" width="125" align="right">
          <template #default="{ row }">
            {{ formatMoney(paymentMap[row.id]?.contractAmount ?? row.contractAmount) }}
          </template>
        </el-table-column>

        <el-table-column label="已收" width="125" align="right">
          <template #default="{ row }">
            {{ formatMoney(paymentMap[row.id]?.receivedAmount) }}
          </template>
        </el-table-column>

        <el-table-column label="未收" width="125" align="right">
          <template #default="{ row }">
            {{ formatMoney(paymentMap[row.id]?.unreceivedAmount) }}
          </template>
        </el-table-column>

        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="CONTRACT_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ row.statusLabel || CONTRACT_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="签署时间" width="170">
          <template #default="{ row }">
            <span v-if="row.signTime">{{ row.signTime }}</span>
            <span v-else class="cell-sub">未签署</span>
          </template>
        </el-table-column>

        <el-table-column label="内容哈希" width="160">
          <template #default="{ row }">
            <div v-if="row.contentHash" class="hash-cell">
              <span class="hash-short" :title="row.contentHash">{{ shortHash(row.contentHash) }}</span>
              <el-button link type="primary" @click="copyHash(row)">
                <Icon icon="ep:copy-document" :size="13" />
              </el-button>
            </div>
            <span v-else class="cell-sub">—</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="280" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm('update', row.id)"
              v-hasPermi="['saas:contract:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="primary"
              :loading="preparingId === row.id"
              @click="openSign(row)"
              v-hasPermi="['saas:contract:sign']"
            >
              签署
            </el-button>
            <el-button
              v-if="row.signedPdfUrl || row.pdfUrl || row.status === 3"
              link
              type="primary"
              :loading="previewingId === row.id"
              @click="handlePreview(row)"
            >
              查看
            </el-button>
            <el-button
              v-if="row.signedPdfUrl || row.pdfUrl || row.status === 3"
              link
              type="primary"
              :loading="downloadingId === row.id"
              @click="handleDownload(row)"
            >
              下载
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="danger"
              @click="handleVoid(row)"
              v-hasPermi="['saas:contract:delete']"
            >
              作废
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <Pagination
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        :total="total"
        @pagination="getList"
      />
    </ContentWrap>

    <ContractForm ref="formRef" @success="getList" />
    <SignDialog ref="signRef" @success="getList" />
    <VerifyDialog ref="verifyRef" />

    <!-- 合同在线查看：在页面内用 iframe 打开，不依赖 window.open（会被浏览器拦截新窗口） -->
    <el-dialog
      v-model="previewVisible"
      :title="previewTitle"
      width="72%"
      top="5vh"
      destroy-on-close
      class="contract-preview-dialog"
    >
      <iframe
        v-if="previewUrl"
        :src="previewUrl"
        class="contract-preview-frame"
        title="合同预览"
      />
      <div v-else class="contract-preview-empty">正在加载合同…</div>
      <template #footer>
        <el-button @click="closePreview">关闭</el-button>
        <el-button type="primary" :loading="downloadingId === previewRow?.id" @click="previewRow && handleDownload(previewRow)">
          下载这份
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import {
  CONTRACT_STATUS,
  downloadContract,
  generateContractPdf,
  getContract,
  getContractPage,
  getContractPaymentSummary,
  voidContract,
  type ContractPaymentVO,
  type ContractVO
} from '@/api/saas/contract'
import { formatMoney } from '@/utils/format'
import { copyText, safeFileName, saveBlob } from './shared'
import ContractForm from './ContractForm.vue'
import SignDialog from './SignDialog.vue'
import VerifyDialog from './VerifyDialog.vue'

defineOptions({ name: 'SaasContract' })

useTitle('电子合同')

const message = useMessage()
const loading = ref(false)
const list = ref<ContractVO[]>([])
const total = ref(0)
/** 每份合同的收款汇总：合同额 / 已收 / 未收 */
const paymentMap = ref<Record<number, ContractPaymentVO>>({})
const preparingId = ref<number>()
const downloadingId = ref<number>()
const previewingId = ref<number>()
const previewVisible = ref(false)
const previewUrl = ref('')
const previewTitle = ref('')
const previewRow = ref<ContractVO>()
const formRef = ref()
const signRef = ref()
const verifyRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: undefined as string | undefined,
  status: undefined as number | undefined
})

const shortHash = (hash: string) => (hash || '').slice(0, 8)

/** 收款汇总按合同逐个取：单条失败不影响整页列表，那一列显示「-」 */
const loadPayments = async (rows: ContractVO[]) => {
  const entries = await Promise.all(
    rows
      .filter((row) => row.id)
      .map(async (row) => {
        try {
          return [row.id as number, await getContractPaymentSummary(row.id as number)] as const
        } catch {
          return [row.id as number, null] as const
        }
      })
  )
  const map: Record<number, ContractPaymentVO> = {}
  entries.forEach(([id, payment]) => {
    if (payment) map[id] = payment
  })
  paymentMap.value = map
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getContractPage(queryParams)
    list.value = data.list || []
    total.value = data.total || 0
    await loadPayments(list.value)
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.keyword = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (type: 'create' | 'update', id?: number) => {
  formRef.value.open(type, id)
}

/**
 * 打开签署台前先确保有 PDF：
 * 草稿没生成过 PDF 时现场生成（顺便拿到 contentHash），否则预览区是空的，用户不知道该签什么
 */
const openSign = async (row: ContractVO) => {
  if (preparingId.value) return
  preparingId.value = row.id
  try {
    let detail: ContractVO = row
    // 草稿（status 1）必须走一次 generate-pdf 才能进「待签署」，否则 sign 会被状态机拦下
    if (!row.pdfUrl || row.status === 1) {
      const { pdfUrl, contentHash } = await generateContractPdf(row.id as number)
      detail = { ...row, pdfUrl, contentHash }
    }
    // 重新取详情：生成后可能有编号 / 哈希等字段变化
    const fresh = await getContract(row.id as number)
    signRef.value.open({ ...detail, ...fresh })
    await getList()
  } finally {
    preparingId.value = undefined
  }
}

/**
 * 在线查看：拿和下载同一份带鉴权的 blob，转 objectURL 交给浏览器内置 PDF 阅读器
 *
 * 为什么不直接 window.open(signedPdfUrl)：文件服务的响应头是
 * `Content-Disposition: attachment`，浏览器只会下载不会预览。
 * 走 blob 就不受这个头影响。
 */
const handlePreview = async (row: ContractVO) => {
  previewingId.value = row.id
  try {
    const blob = await downloadContract(row.id as number)
    // 每开一次都要先把上一个 objectURL 释放，否则连点几次会一直占着内存
    revokePreviewUrl()
    previewUrl.value = URL.createObjectURL(new Blob([blob], { type: 'application/pdf' }))
    previewTitle.value = `${row.contractNo || ''} ${row.title || ''}`.trim() || '合同预览'
    previewRow.value = row
    previewVisible.value = true
  } catch {
    message.error('查看失败：这份合同还没有可用的 PDF')
  } finally {
    previewingId.value = undefined
  }
}

const revokePreviewUrl = () => {
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
    previewUrl.value = ''
  }
}

const closePreview = () => {
  previewVisible.value = false
  revokePreviewUrl()
}

/**
 * 下载：优先走后端 download（带鉴权、返回签章版）
 * 失败时退回 pdfUrl / signedPdfUrl 直连，至少别让人点了没反应
 */
const handleDownload = async (row: ContractVO) => {
  downloadingId.value = row.id
  try {
    const blob = await downloadContract(row.id as number)
    const name = safeFileName(`${row.contractNo || row.id}_${row.title}`) + '.pdf'
    saveBlob(blob, name)
  } catch {
    const url = row.signedPdfUrl || row.pdfUrl
    if (url) window.open(url, '_blank')
    else message.error('下载失败：这份合同还没有 PDF')
  } finally {
    downloadingId.value = undefined
  }
}

const copyHash = async (row: ContractVO) => {
  if (!row.contentHash) return
  const ok = await copyText(row.contentHash)
  ok ? message.success('完整哈希已复制') : message.error('复制失败，请手动选择')
}

const handleVoid = async (row: ContractVO) => {
  await message.delConfirm(`确定作废合同「${row.title}」吗？作废后不可恢复。`)
  await voidContract(row.id as number)
  message.success('合同已作废')
  await getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
}

.hash-cell {
  display: flex;
  align-items: center;
  gap: 4px;
}

.hash-short {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
}

/* 合同在线查看：iframe 必须给定高度，否则在弹窗里会塌成 0 */
.contract-preview-frame {
  width: 100%;
  height: 72vh;
  border: 0;
  background: var(--el-fill-color-lighter);
}

.contract-preview-empty {
  height: 72vh;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--el-text-color-secondary);
}
</style>
