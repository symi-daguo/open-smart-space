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
        <el-form-item label="盘点单号" prop="takeNo">
          <el-input
            v-model="queryParams.takeNo"
            placeholder="PDyyyyMMdd"
            clearable
            class="!w-180px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="仓库" prop="warehouseId">
          <el-select v-model="queryParams.warehouseId" placeholder="全部仓库" clearable class="!w-170px">
            <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option
              v-for="(item, key) in STOCK_TAKE_STATUS"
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
            @click="openCreate"
            v-hasPermi="['saas:stock:take:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新建盘点
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 张盘点单
          <span class="sub-hint">
            审核通过才动库存：按「实盘 - 账面」的差异逐行落账，生成盘盈/盘亏流水
          </span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="盘点单" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.takeNo }}</div>
            <div class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.warehouseName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || STOCK_TAKE_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="明细行" width="90" align="center">
          <template #default="{ row }">
            <span class="num">{{ row.itemCount || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="盘盈" width="150" align="right">
          <template #default="{ row }">
            <span v-if="row.profitQtyTotal" class="profit">
              +{{ row.profitQtyTotal }} 件 / {{ money(row.profitAmount) }}
            </span>
            <span v-else class="cell-sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="盘亏" width="150" align="right">
          <template #default="{ row }">
            <span v-if="row.lossQtyTotal" class="loss">
              -{{ row.lossQtyTotal }} 件 / {{ money(row.lossAmount) }}
            </span>
            <span v-else class="cell-sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="经办 / 审核" width="150">
          <template #default="{ row }">
            <div class="cell-main">{{ row.operatorName || '—' }}</div>
            <div class="cell-sub">{{ row.auditorName ? '审核：' + row.auditorName : '未审核' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="editable(row)"
              link
              type="primary"
              @click="openTakeForm(row.id, false)"
              v-hasPermi="['saas:stock:take:update']"
            >
              录入
            </el-button>
            <el-button v-else link type="primary" @click="openTakeForm(row.id, true)">
              详情
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="warning"
              @click="handleSubmit(row)"
              v-hasPermi="['saas:stock:take:submit']"
            >
              提交
            </el-button>
            <el-button
              v-if="row.status === 3"
              link
              type="success"
              @click="handleApprove(row)"
              v-hasPermi="['saas:stock:take:audit']"
            >
              审核
            </el-button>
            <el-button
              v-if="row.status <= 3"
              link
              type="danger"
              @click="handleCancel(row)"
              v-hasPermi="['saas:stock:take:cancel']"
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
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- 新建盘点：只选仓库与范围，明细由后端按余额快照生成 -->
    <TakeCreateForm ref="takeCreateRef" @created="onCreated" />

    <TakeForm ref="takeFormRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  getStockTakePage,
  submitStockTake,
  approveStockTake,
  cancelStockTake,
  getWarehouseSimpleList,
  STOCK_TAKE_STATUS,
  type StockTakeVO
} from '@/api/saas/stock'
import TakeCreateForm from './TakeCreateForm.vue'
import TakeForm from './TakeForm.vue'

defineOptions({ name: 'SaasStockTake' })

useTitle('库存盘点')

const message = useMessage()

const loading = ref(true)
const list = ref<StockTakeVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const warehouseList = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  takeNo: undefined as string | undefined,
  warehouseId: undefined as number | undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getStockTakePage(queryParams)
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
  queryParams.takeNo = undefined
  queryParams.warehouseId = undefined
  queryParams.status = undefined
  handleQuery()
}

const statusTag = (status: number) => STOCK_TAKE_STATUS[status]?.type || 'info'
const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))
/** 草稿和盘点中才能改实盘数；已审核是终态，其余状态只读 */
const editable = (row: StockTakeVO) => row.status === 1 || row.status === 2

// ============ 新建 / 明细弹窗 ============

const takeCreateRef = ref()
const takeFormRef = ref()

const openCreate = () => {
  takeCreateRef.value?.open()
}

/** 建完直接进录入页：中间再多一次点击没有意义 */
const onCreated = async (id: number) => {
  await getList()
  openTakeForm(id, false)
}

const openTakeForm = (id: number, readonly: boolean) => {
  takeFormRef.value?.open(id, readonly)
}

const handleSubmit = async (row: StockTakeVO) => {
  await message.confirm(`提交盘点单「${row.takeNo}」给店长审核？提交后不能再改实盘数量。`)
  await submitStockTake(row.id)
  message.success('已提交审核')
  await getList()
}

/**
 * 审核 = 按差异动库存，所以把「盈亏多少」在确认框里再念一遍：
 * 点错一次就是一次真实的库存变动，而且已审核不可回退。
 */
const handleApprove = async (row: StockTakeVO) => {
  await message.confirm(
    `确认审核通过「${row.takeNo}」？\n盘盈 ${row.profitQtyTotal || 0} 件 / 盘亏 ${
      row.lossQtyTotal || 0
    } 件，审核后库存立即调整且不可撤销。`,
    '审核盘点单'
  )
  const { value } = await message.prompt('审核意见（可留空）', '审核意见')
  await approveStockTake(row.id, value || undefined)
  message.success('审核通过，差异已落账')
  await getList()
}

const handleCancel = async (row: StockTakeVO) => {
  await message.delConfirm(`作废盘点单「${row.takeNo}」？作废后不会调整库存，单据保留可查。`)
  await cancelStockTake(row.id)
  message.success('已作废')
  await getList()
}

onMounted(async () => {
  await getList()
  const warehouses = await getWarehouseSimpleList()
  warehouseList.value = warehouses || []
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

.profit {
  color: var(--success-text);
  font-variant-numeric: tabular-nums;
}

.loss {
  color: var(--danger-text);
  font-variant-numeric: tabular-nums;
}
</style>
