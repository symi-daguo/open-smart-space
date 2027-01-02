<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="doc-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" ref="queryFormRef" :inline="true" label-width="82px">
        <el-form-item label="关键词" prop="keyword">
          <el-input
            v-model="queryParams.keyword"
            placeholder="单号 / 标题"
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目" prop="projectId">
          <el-select v-model="queryParams.projectId" placeholder="全部项目" clearable filterable class="!w-200px">
            <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型" prop="changeType">
          <el-select v-model="queryParams.changeType" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in CHANGE_ORDER_TYPE" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option v-for="(v, k) in CHANGE_ORDER_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:project:change-order:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建变更单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 张变更单
          <span class="sub-hint">当前页待确认 <b>{{ pendingCount }}</b> 张</span>
          <span class="sub-hint">当前页已确认金额合计 <b>{{ formatAmount(confirmedAmount) }}</b></span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="变更单号" min-width="170">
          <template #default="{ row }">
            <div class="cell-main">{{ row.changeNo || '—' }}</div>
            <div class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="项目" min-width="180">
          <template #default="{ row }">
            <div class="cell-main">{{ row.projectName || '项目 #' + row.projectId }}</div>
            <div class="cell-sub">ID {{ row.projectId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="标题" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.title }}</template>
        </el-table-column>
        <el-table-column label="类型" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="typeTag(row.changeType)" effect="light" round>
              {{ CHANGE_ORDER_TYPE[row.changeType]?.label || row.changeType || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="变更金额" width="130" align="right">
          <template #default="{ row }">
            <span class="amount-text" :class="amountClass(row.amount)">{{ formatAmount(row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || CHANGE_ORDER_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="确认时间" width="150">
          <template #default="{ row }">
            <span>{{ row.confirmTime ? formatDate(row.confirmTime, 'YYYY-MM-DD HH:mm') : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm('view', row.id)">详情</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm('edit', row.id)"
              v-hasPermi="['saas:project:change-order:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm('view', row.id)"
              v-hasPermi="['saas:project:change-order:update']"
            >
              提交确认
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="success"
              @click="openForm('view', row.id)"
              v-hasPermi="['saas:project:change-order:confirm']"
            >
              确认/拒绝
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="danger"
              @click="handleCancel(row)"
              v-hasPermi="['saas:project:change-order:cancel']"
            >
              作废
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 5"
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:project:change-order:delete']"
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

    <ChangeOrderForm ref="formRef" :project-list="projectList" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getProjectPage } from '@/api/saas/project'
import {
  CHANGE_ORDER_TYPE,
  CHANGE_ORDER_STATUS,
  getChangeOrderPage,
  cancelChangeOrder,
  deleteChangeOrder,
  type ChangeOrderVO
} from '@/api/saas/project/change-order'
import ChangeOrderForm from './ChangeOrderForm.vue'

defineOptions({ name: 'SaasProjectChangeOrder' })

useTitle('项目变更单')

const message = useMessage()
const route = useRoute()

const loading = ref(true)
const list = ref<ChangeOrderVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const formRef = ref()
const projectList = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: undefined as string | undefined,
  projectId: undefined as string | number | undefined,
  changeType: undefined as string | undefined,
  status: undefined as number | undefined
})

/** 汇总口径：只按当前页数据计算，不向后端另取统计 */
const pendingCount = computed(() => list.value.filter((row) => row.status === 2).length)
const confirmedAmount = computed(() =>
  list.value
    .filter((row) => row.status === 3)
    .reduce((sum, row) => sum + Number(row.amount ?? 0), 0)
)

const statusTag = (status?: number) => CHANGE_ORDER_STATUS[status || 0]?.type || 'info'
const typeTag = (type?: string) => CHANGE_ORDER_TYPE[type || '']?.type || 'info'

const amountClass = (amount?: number | string) => {
  const n = Number(amount ?? 0)
  return n < 0 ? 'amount-negative' : 'amount-positive'
}

const formatAmount = (amount?: number | string) => {
  if (amount == null || amount === '') return '—'
  const n = Number(amount)
  if (Number.isNaN(n)) return '—'
  const sign = n > 0 ? '+' : ''
  return sign + n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getChangeOrderPage(queryParams)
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
  queryParams.keyword = undefined
  queryParams.projectId = undefined
  queryParams.changeType = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (mode: 'create' | 'edit' | 'view', id?: number | string) => {
  formRef.value?.open(mode, id)
}

const handleCancel = async (row: ChangeOrderVO) => {
  await message.confirm(`作废变更单「${row.changeNo || row.id}」？作废后单据保留可查，如需调整请重新开单。`)
  await cancelChangeOrder(row.id)
  message.success('已作废')
  await getList()
}

const handleDelete = async (row: ChangeOrderVO) => {
  await message.delConfirm(`删除变更单「${row.changeNo || row.id}」？删除后不可恢复。`)
  await deleteChangeOrder(row.id)
  message.success('已删除')
  await getList()
}

onMounted(async () => {
  // 从项目详情「单据 → 变更单」跳过来时带 projectId，直接按项目过滤
  const pid = route.query.projectId == null ? undefined : String(route.query.projectId)
  if (pid) queryParams.projectId = pid
  await getList()
  const page = await getProjectPage({ pageNo: 1, pageSize: 100 })
  projectList.value = page?.list || []
})
</script>

<style lang="scss" scoped>
.doc-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.left-hint {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.sub-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.amount-text {
  font-variant-numeric: tabular-nums;
}

.amount-positive {
  color: var(--el-color-success, var(--color-palette-10b981));
}

.amount-negative {
  color: var(--el-color-danger, var(--color-palette-ef4444));
}
</style>
