<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="receivable-page">
    <!-- 顶部概览卡片 -->
    <div class="overview-grid">
      <div class="stat-card" v-for="card in overviewCards" :key="card.label">
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-value" :class="card.valueClass">{{ card.value }}</div>
        <div class="stat-sub" v-if="card.sub">{{ card.sub }}</div>
      </div>
    </div>

    <!-- 账龄分布 -->
    <ContentWrap class="aging-wrap">
      <div class="aging-title">账龄分布（仅未收清节点）</div>
      <div class="aging-grid">
        <div class="aging-item" v-for="item in summary.aging" :key="item.bucket">
          <div class="aging-bucket">{{ item.bucket }}</div>
          <div class="aging-amount">{{ formatAmount(item.amount) }}</div>
          <div class="aging-count">{{ formatCount(item.count) }} 笔</div>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap>
      <el-form class="search-form" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="项目ID">
          <el-input
            v-model="queryParams.projectId"
            placeholder="关联项目编号"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="客户ID">
          <el-input
            v-model="queryParams.customerId"
            placeholder="关联客户编号"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option
              v-for="(item, key) in STATUS_MAP"
              :key="key"
              :label="item.label"
              :value="Number(key)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="节点类型">
          <el-select v-model="queryParams.stage" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(label, key) in STAGE_MAP" :key="key" :label="label" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input
            v-model="queryParams.keyword"
            placeholder="节点名称"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="仅看逾期">
          <el-checkbox v-model="queryParams.overdueOnly" />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" />搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" />重置</el-button>
          <el-button
            type="primary"
            plain
            v-hasPermi="['fms:receivable:create']"
            @click="openCreate"
          >
            <Icon icon="ep:plus" class="mr-5px" />新建节点
          </el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" class="receivable-table" row-key="id">
        <el-table-column label="节点名称" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="cell-main">{{ row.planName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="节点类型" width="100" align="center">
          <template #default="{ row }">{{ stageText(row.stage) }}</template>
        </el-table-column>
        <el-table-column label="关联项目" width="110">
          <template #default="{ row }">{{ row.projectId || '—' }}</template>
        </el-table-column>
        <el-table-column label="关联客户" width="110">
          <template #default="{ row }">{{ row.customerId || '—' }}</template>
        </el-table-column>
        <el-table-column label="应收金额" width="120" align="right">
          <template #default="{ row }">{{ formatMoney(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="已收金额" width="120" align="right">
          <template #default="{ row }">{{ formatMoney(row.receivedAmount) }}</template>
        </el-table-column>
        <el-table-column label="未收余额" width="120" align="right">
          <template #default="{ row }">
            <span class="cell-main">{{ formatMoney(row.outstanding) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="应收日期" width="110">
          <template #default="{ row }">{{ row.dueDate || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="STATUS_MAP[row.status]?.type || 'info'" effect="light" round>
              {{ STATUS_MAP[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="账龄 / 逾期" width="120" align="center">
          <template #default="{ row }">
            <span v-if="row.overdue" class="overdue-text">逾期 {{ row.overdueDays }} 天</span>
            <span v-else>{{ row.agingBucket || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.remark || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="230" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="canReceive(row)"
              link
              type="primary"
              v-hasPermi="['fms:receivable:receive']"
              @click="openReceive(row)"
            >
              收款登记
            </el-button>
            <el-button
              v-if="canEdit(row)"
              link
              type="primary"
              v-hasPermi="['fms:receivable:update']"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="canCancel(row)"
              link
              type="warning"
              v-hasPermi="['fms:receivable:cancel']"
              @click="handleCancel(row)"
            >
              作废
            </el-button>
            <el-button
              v-if="canDelete(row)"
              link
              type="danger"
              v-hasPermi="['fms:receivable:delete']"
              @click="handleDelete(row)"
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
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        :total="total"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- 新增 / 编辑节点 -->
    <el-dialog
      v-model="formVisible"
      :title="form.id ? '编辑应收节点' : '新建应收节点'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" label-width="96px">
        <el-form-item label="节点名称" required>
          <el-input v-model="form.planName" placeholder="如：首期定金" maxlength="128" />
        </el-form-item>
        <el-form-item label="节点类型">
          <el-select v-model="form.stage" class="!w-100%">
            <el-option label="定金" value="deposit" />
            <el-option label="进度款" value="progress" />
            <el-option label="尾款" value="final" />
            <el-option label="其他" value="other" />
          </el-select>
        </el-form-item>
        <el-form-item label="应收金额" required>
          <el-input-number
            v-model="form.amount"
            :min="0.01"
            :precision="2"
            :step="1000"
            class="!w-100%"
            placeholder="0.00"
          />
        </el-form-item>
        <el-form-item label="客户编号">
          <el-input v-model="form.customerId" placeholder="可空" clearable />
        </el-form-item>
        <el-form-item label="项目编号">
          <el-input v-model="form.projectId" placeholder="可空" clearable />
        </el-form-item>
        <el-form-item label="合同编号">
          <el-input v-model="form.contractId" placeholder="可空" clearable />
        </el-form-item>
        <el-form-item label="应收日期">
          <el-date-picker
            v-model="form.dueDate"
            type="date"
            placeholder="选择日期"
            format="YYYY-MM-DD"
            value-format="YYYY-MM-DD"
            class="!w-100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 收款登记 -->
    <el-dialog
      v-model="receiveVisible"
      title="收款登记"
      width="520px"
      destroy-on-close
    >
      <el-form :model="receiveForm" label-width="96px">
        <el-form-item label="应收节点">
          <span class="cell-main">{{ receiveRow?.planName }}</span>
        </el-form-item>
        <el-form-item label="本次收款" required>
          <el-input-number
            v-model="receiveForm.amount"
            :min="0.01"
            :precision="2"
            :step="1000"
            class="!w-100%"
          />
        </el-form-item>
        <el-form-item label="收款时间">
          <el-date-picker
            v-model="receiveForm.receiveTime"
            type="datetime"
            placeholder="默认为当前时间"
            format="YYYY-MM-DD HH:mm:ss"
            value-format="YYYY-MM-DD HH:mm:ss"
            class="!w-100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="receiveForm.remark" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="receiveVisible = false">取消</el-button>
        <el-button type="primary" :loading="receiveLoading" @click="submitReceive">确认收款</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { useMessage } from '@/hooks/web/useMessage'
import { ContentWrap } from '@/components/ContentWrap'
import {
  createReceivablePlan,
  cancelReceivablePlan,
  deleteReceivablePlan,
  getReceivablePlanPage,
  getReceivableSummary,
  registerReceivableReceive,
  updateReceivablePlan,
  type ReceivablePlanVO,
  type ReceivablePlanSummary
} from '@/api/saas/finance/receivable'
import { formatAmount, formatCount, formatMoney } from '@/utils/format'

defineOptions({ name: 'FmsReceivable' })

useTitle('应收台账')

const message = useMessage()
const loading = ref(false)
const formLoading = ref(false)
const receiveLoading = ref(false)

const list = ref<ReceivablePlanVO[]>([])
const total = ref(0)
const summary = ref<ReceivablePlanSummary>({
  totalAmount: 0,
  receivedAmount: 0,
  outstandingAmount: 0,
  overdueAmount: 0,
  overdueCount: 0,
  aging: []
})

const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  projectId: '',
  customerId: '',
  status: undefined as number | undefined,
  stage: '',
  keyword: '',
  overdueOnly: false
})

/** 状态字典：1 待收 2 部分收款 3 已收清 4 已取消 */
const STATUS_MAP: Record<number, { label: string; type: string }> = {
  1: { label: '待收', type: 'warning' },
  2: { label: '部分收款', type: 'primary' },
  3: { label: '已收清', type: 'success' },
  4: { label: '已取消', type: 'info' }
}

/** 节点类型字典：deposit 定金 / progress 进度款 / final 尾款 / other 其他 */
const STAGE_MAP: Record<string, string> = {
  deposit: '定金',
  progress: '进度款',
  final: '尾款',
  other: '其他'
}

const stageText = (stage?: string) => (stage ? STAGE_MAP[stage] || stage : '其他')

// ==================== 列表与汇总 ====================

const getList = async () => {
  loading.value = true
  try {
    const data: any = await getReceivablePlanPage(queryParams)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

const getSummary = async () => {
  try {
    const data: ReceivablePlanSummary = await getReceivableSummary({
      projectId: queryParams.projectId || undefined,
      customerId: queryParams.customerId || undefined
    })
    if (data) summary.value = data
  } catch {
    // 汇总失败不影响列表加载，卡片保持空态
  }
}

const loadAll = async () => {
  await Promise.all([getList(), getSummary()])
}

const handleQuery = () => {
  queryParams.pageNo = 1
  loadAll()
}

const resetQuery = () => {
  queryParams.projectId = ''
  queryParams.customerId = ''
  queryParams.status = undefined
  queryParams.stage = ''
  queryParams.keyword = ''
  queryParams.overdueOnly = false
  handleQuery()
}

// ==================== 新增 / 编辑 ====================

const formVisible = ref(false)
const formRef = ref()
const form = reactive({
  id: undefined as number | string | undefined,
  planName: '',
  stage: 'other',
  amount: undefined as number | undefined,
  customerId: '',
  projectId: '',
  contractId: '',
  dueDate: '',
  remark: ''
})

const resetForm = () => {
  form.id = undefined
  form.planName = ''
  form.stage = 'other'
  form.amount = undefined
  form.customerId = ''
  form.projectId = ''
  form.contractId = ''
  form.dueDate = ''
  form.remark = ''
}

const openCreate = () => {
  resetForm()
  formVisible.value = true
}

const openEdit = (row: ReceivablePlanVO) => {
  resetForm()
  form.id = row.id
  form.planName = row.planName || ''
  form.stage = row.stage || 'other'
  form.amount = Number(row.amount ?? 0)
  form.customerId = row.customerId != null ? String(row.customerId) : ''
  form.projectId = row.projectId != null ? String(row.projectId) : ''
  form.contractId = row.contractId != null ? String(row.contractId) : ''
  form.dueDate = row.dueDate || ''
  form.remark = row.remark || ''
  formVisible.value = true
}

const submitForm = async () => {
  if (!form.planName.trim()) {
    message.warning('请填写节点名称')
    return
  }
  if (!form.amount || Number(form.amount) <= 0) {
    message.warning('应收金额必须大于 0')
    return
  }
  formLoading.value = true
  try {
    const payload = {
      id: form.id,
      planName: form.planName.trim(),
      stage: form.stage,
      amount: form.amount,
      customerId: form.customerId || undefined,
      projectId: form.projectId || undefined,
      contractId: form.contractId || undefined,
      dueDate: form.dueDate || undefined,
      remark: form.remark || undefined
    }
  if (form.id) {
    await updateReceivablePlan(payload)
    message.success('已更新')
  } else {
    await createReceivablePlan(payload)
    message.success('已新建')
  }
  formVisible.value = false
  await loadAll()
  } finally {
    formLoading.value = false
  }
}

// ==================== 收款登记 ====================

const receiveVisible = ref(false)
const receiveRow = ref<ReceivablePlanVO | null>(null)
const receiveForm = reactive({
  amount: undefined as number | undefined,
  receiveTime: '',
  remark: ''
})

const openReceive = (row: ReceivablePlanVO) => {
  receiveRow.value = row
  receiveForm.amount = Number(row.outstanding ?? row.amount ?? 0)
  receiveForm.receiveTime = ''
  receiveForm.remark = ''
  receiveVisible.value = true
}

const submitReceive = async () => {
  if (!receiveRow.value) return
  if (!receiveForm.amount || Number(receiveForm.amount) <= 0) {
    message.warning('本次收款金额必须大于 0')
    return
  }
  receiveLoading.value = true
  try {
    await registerReceivableReceive({
      id: receiveRow.value.id,
      amount: receiveForm.amount,
      receiveTime: receiveForm.receiveTime || undefined,
      remark: receiveForm.remark || undefined
    })
    message.success('收款已登记')
    receiveVisible.value = false
    await loadAll()
  } finally {
    receiveLoading.value = false
  }
}

// ==================== 作废 / 删除 ====================

const receivedIsZero = (row: ReceivablePlanVO) => Number(row.receivedAmount ?? 0) === 0

const canReceive = (row: ReceivablePlanVO) => row.status === 1 || row.status === 2
const canEdit = (row: ReceivablePlanVO) => row.status === 1 || row.status === 2
const canCancel = (row: ReceivablePlanVO) => canReceive(row) && receivedIsZero(row)
const canDelete = (row: ReceivablePlanVO) => row.status === 4 || (canReceive(row) && receivedIsZero(row))

const handleCancel = async (row: ReceivablePlanVO) => {
  await message.confirm(`确定作废应收节点「${row.planName}」吗？作废后不可恢复。`)
  await cancelReceivablePlan(row.id)
  message.success('已作废')
  await loadAll()
}

const handleDelete = async (row: ReceivablePlanVO) => {
  await message.delConfirm(`确定删除应收节点「${row.planName}」吗？删除后不可恢复。`)
  await deleteReceivablePlan(row.id)
  message.success('已删除')
  await loadAll()
}

// ==================== 概览卡片 ====================

const overviewCards = ref<Array<{ label: string; value: string; sub?: string; valueClass?: string }>>([])
const buildOverview = () => {
  const s = summary.value
  overviewCards.value = [
    { label: '应收总额', value: formatMoney(s.totalAmount) },
    { label: '已收金额', value: formatMoney(s.receivedAmount) },
    { label: '未收余额', value: formatMoney(s.outstandingAmount) },
    {
      label: '逾期金额',
      value: formatMoney(s.overdueAmount),
      sub: `逾期 ${formatCount(s.overdueCount)} 笔`,
      valueClass: 'overdue-text'
    }
  ]
}

// 汇总变化后同步概览卡片
watch(summary, buildOverview, { immediate: true })

onMounted(loadAll)
</script>

<style lang="scss" scoped>
.receivable-page {
  min-width: 0;
}

.overview-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}

.stat-card {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-bg-color);
  padding: 16px;
  box-shadow: var(--el-box-shadow-light);
}

.stat-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.stat-value {
  margin-top: 8px;
  font-size: 22px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.stat-sub {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.aging-wrap {
  margin-bottom: 12px;
}

.aging-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  margin-bottom: 12px;
}

.aging-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  gap: 12px;
}

.aging-item {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 12px;
  background: var(--el-fill-color-blank);
}

.aging-bucket {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.aging-amount {
  margin-top: 6px;
  font-size: 18px;
  font-weight: 600;
}

.aging-count {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.search-form {
  flex-wrap: wrap;
}

.receivable-table {
  width: 100%;
}

.cell-main {
  font-weight: 500;
  color: var(--el-text-color-primary);
}

.overdue-text {
  color: var(--el-color-danger);
  font-weight: 600;
}

@media (max-width: 768px) {
  .overview-grid,
  .aging-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 390px) {
  .overview-grid,
  .aging-grid {
    grid-template-columns: 1fr;
  }
}
</style>
