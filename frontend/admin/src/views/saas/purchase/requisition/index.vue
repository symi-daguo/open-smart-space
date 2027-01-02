<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="req-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="要货单号">
          <el-input
            v-model="queryParams.reqNo"
            placeholder="YL..."
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option
              v-for="(v, k) in REQUISITION_STATUS"
              :key="k"
              :label="v.label"
              :value="Number(k)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="创建时间">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            class="!w-250px"
            @change="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm()"
            v-hasPermi="['saas:purchase-requisition:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新建要货单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="hint">
        共 <b>{{ total }}</b> 张要货单
        <span class="sub">项目现场提料 → 审批通过 → 一键转采购单（生成采购单草稿）</span>
      </div>

      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="要货单" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.reqNo }}</div>
            <div class="cell-sub">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="项目" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.projectName || '—' }}</template>
        </el-table-column>
        <el-table-column label="需求日期" width="120" align="center">
          <template #default="{ row }">{{ row.requireDate || '—' }}</template>
        </el-table-column>
        <el-table-column label="申请人" width="110">
          <template #default="{ row }">{{ row.applicantName || '—' }}</template>
        </el-table-column>
        <el-table-column label="明细" width="80" align="center">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.itemCount || 0 }} 项</span>
          </template>
        </el-table-column>
        <el-table-column label="期望金额" width="130" align="right">
          <template #default="{ row }">
            <span class="amount">¥{{ money(row.totalAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="REQUISITION_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ row.statusLabel || REQUISITION_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="审批 / 转单" min-width="170">
          <template #default="{ row }">
            <div class="cell-sub">
              {{ row.approverName ? '审批：' + row.approverName : '未审批' }}
            </div>
            <div v-if="row.approveOpinion" class="cell-sub ellipsis">
              意见：{{ row.approveOpinion }}
            </div>
            <div v-if="row.convertedOrderNo" class="cell-main">
              已转 {{ row.convertedOrderNo }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
            <el-button
              v-if="row.status === 1 || row.status === 4"
              link
              type="primary"
              @click="openForm(row.id)"
              v-hasPermi="['saas:purchase-requisition:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 4"
              link
              type="warning"
              @click="handleSubmit(row)"
              v-hasPermi="['saas:purchase-requisition:submit']"
            >
              提交
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="success"
              @click="handleApprove(row)"
              v-hasPermi="['saas:purchase-requisition:approve']"
            >
              通过
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="danger"
              @click="handleReject(row)"
              v-hasPermi="['saas:purchase-requisition:approve']"
            >
              驳回
            </el-button>
            <el-button
              v-if="row.status === 3"
              link
              type="primary"
              @click="handleConvert(row)"
              v-hasPermi="['saas:purchase-requisition:convert']"
            >
              转采购单
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 4"
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:purchase-requisition:delete']"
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
        @pagination="getList"
      />
    </ContentWrap>

    <RequisitionForm ref="formRef" @success="getList" />
    <RequisitionDetail ref="detailRef" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  REQUISITION_STATUS,
  getRequisitionPage,
  deleteRequisition,
  submitRequisition,
  approveRequisition,
  rejectRequisition,
  convertRequisition
} from '@/api/saas/purchase'
import RequisitionForm from './RequisitionForm.vue'
import RequisitionDetail from './RequisitionDetail.vue'

defineOptions({ name: 'SaasPurchaseRequisition' })

useTitle('要货单')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const dateRange = ref<any>()
const formRef = ref()
const detailRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  reqNo: undefined as string | undefined,
  status: undefined as number | undefined
})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const buildParams = () => {
  const params: any = { ...queryParams }
  if (dateRange.value && dateRange.value.length === 2) {
    params.createTimeBegin = `${dateRange.value[0]} 00:00:00`
    params.createTimeEnd = `${dateRange.value[1]} 23:59:59`
  }
  return params
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getRequisitionPage(buildParams())
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.reqNo = undefined
  queryParams.status = undefined
  dateRange.value = undefined
  handleQuery()
}

const openForm = (id?: number) => formRef.value.open(id)
const openDetail = (id: number) => detailRef.value.open(id)

const handleSubmit = async (row: any) => {
  await message.confirm(`提交要货单「${row.reqNo}」给审批人？提交后不能再改明细。`)
  await submitRequisition(row.id)
  message.success('已提交，等待审批')
  await getList()
}

const handleApprove = async (row: any) => {
  const { value } = await message.prompt('审批意见（可留空）', '审批通过')
  await approveRequisition(row.id, value || undefined)
  message.success('已通过，可转采购单')
  await getList()
}

/** 驳回必须写原因：后端会拒绝空原因，前端先拦一道，省一次失败请求 */
const handleReject = async (row: any) => {
  const { value } = await message.prompt('驳回原因（必填）', '驳回')
  if (!value || !value.trim()) {
    message.warning('驳回原因不能为空')
    return
  }
  await rejectRequisition(row.id, value.trim())
  message.success('已驳回')
  await getList()
}

const handleConvert = async (row: any) => {
  await message.confirm(
    `把要货单「${row.reqNo}」转成采购单？\n会生成一张采购单草稿（金额按期望单价），转单后不可再转第二次。`,
    '转采购单'
  )
  const orderId = await convertRequisition(row.id)
  message.success(`已生成采购单（编号 ${orderId}），请到采购单页继续处理`)
  await getList()
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除要货单「${row.reqNo}」吗？`)
  await deleteRequisition(row.id)
  message.success('删除成功')
  await getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.req-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.hint {
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.sub {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary);
}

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
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.amount {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--text-primary, var(--color-palette-17407f));
}
</style>
