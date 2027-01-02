<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="stock-page">
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="82px"
      >
        <el-form-item label="出货单号" prop="outNo">
          <el-input
            v-model="queryParams.outNo"
            placeholder="XMyyyyMMdd"
            clearable
            class="!w-180px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目" prop="projectId">
          <el-select
            v-model="queryParams.projectId"
            placeholder="输入项目名搜索"
            filterable
            remote
            clearable
            :remote-method="searchProject"
            :loading="projectLoading"
            class="!w-220px"
          >
            <el-option v-for="p in projectOptions" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="仓库" prop="warehouseId">
          <el-select v-model="queryParams.warehouseId" placeholder="全部仓库" clearable class="!w-160px">
            <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-120px">
            <el-option
              v-for="(item, key) in STOCK_PROJECT_OUT_STATUS"
              :key="key"
              :label="item.label"
              :value="Number(key)"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm()"
            v-hasPermi="['saas:stock:projectout:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新建出货单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 张出货单
          <span class="sub-hint">成本按出货瞬间的加权成本快照，之后成本变动不影响历史单据</span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="出货单" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.outNo }}</div>
            <div class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="项目" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.projectName || '—' }}</template>
        </el-table-column>
        <el-table-column label="仓库" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.warehouseName || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || STOCK_PROJECT_OUT_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="行 / 数量" width="100" align="center">
          <template #default="{ row }">
            <span class="num">{{ row.itemCount || 0 }} 行 / {{ row.totalQty || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="成本合计" width="130" align="right">
          <template #default="{ row }">
            <span class="num">￥{{ money(row.totalCostAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="领用人" width="110">
          <template #default="{ row }">{{ row.receiverName || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm(row.id)"
              v-hasPermi="['saas:stock:projectout:update']"
            >
              编辑
            </el-button>
            <el-button v-else link type="primary" @click="openForm(row.id, true)">详情</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="warning"
              :loading="actingId === row.id"
              :disabled="!!actingId"
              @click="handleSubmit(row)"
              v-hasPermi="['saas:stock:projectout:submit']"
            >
              提交
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="success"
              :disabled="!!actingId"
              @click="openShip(row.id)"
              v-hasPermi="['saas:stock:projectout:ship']"
            >
              出货
            </el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="danger"
              :loading="actingId === row.id"
              :disabled="!!actingId"
              @click="handleDelete(row)"
              v-hasPermi="['saas:stock:projectout:delete']"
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

    <ProjectOutForm ref="formRef" @success="getList" />
    <ShipForm ref="shipFormRef" type="project-out" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getProjectPage } from '@/api/saas/project'
import {
  deleteProjectOut,
  getProjectOutPage,
  getWarehouseSimpleList,
  submitProjectOut,
  STOCK_PROJECT_OUT_STATUS,
  type StockProjectOutVO
} from '@/api/saas/stock'
import ProjectOutForm from './Form.vue'
import ShipForm from '../ShipForm.vue'

defineOptions({ name: 'SaasStockProjectOut' })

useTitle('项目出货单')

const message = useMessage()

const loading = ref(true)
const list = ref<StockProjectOutVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const warehouseList = ref<any[]>([])
const projectOptions = ref<any[]>([])
const projectLoading = ref(false)

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  outNo: undefined as string | undefined,
  projectId: undefined as number | undefined,
  warehouseId: undefined as number | undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getProjectOutPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const searchProject = async (keyword: string) => {
  projectLoading.value = true
  try {
    const data = await getProjectPage({ pageNo: 1, pageSize: 30, name: keyword || undefined })
    projectOptions.value = data.list || []
  } finally {
    projectLoading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.outNo = undefined
  queryParams.projectId = undefined
  queryParams.warehouseId = undefined
  queryParams.status = undefined
  handleQuery()
}

const statusTag = (status: number) => STOCK_PROJECT_OUT_STATUS[status]?.type || 'info'
const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))

const formRef = ref()
const shipFormRef = ref()
/** 正在提交的行：非空时禁用所有行级动作，避免连点触发第二次状态流转 */
const actingId = ref<number>()

const openForm = (id?: number, readonly = false) => {
  formRef.value?.open(id, readonly)
}

const openShip = (id: number) => {
  shipFormRef.value?.open(id)
}

const handleSubmit = async (row: StockProjectOutVO) => {
  await message.confirm(`提交出货单「${row.outNo}」到待出货？提交后不能再改明细。`)
  actingId.value = row.id
  try {
    await submitProjectOut(row.id)
    message.success('已提交，等待出货')
    await getList()
  } finally {
    actingId.value = undefined
  }
}

const handleDelete = async (row: StockProjectOutVO) => {
  await message.delConfirm(`删除出货单「${row.outNo}」？仅草稿可删，删除后不可恢复。`)
  actingId.value = row.id
  try {
    await deleteProjectOut(row.id)
    message.success('已删除')
    await getList()
  } finally {
    actingId.value = undefined
  }
}

onMounted(async () => {
  await getList()
  warehouseList.value = (await getWarehouseSimpleList()) || []
})
</script>

<style lang="scss" scoped>
.stock-page {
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
  color: var(--text-secondary);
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

.num {
  font-variant-numeric: tabular-nums;
}
</style>
