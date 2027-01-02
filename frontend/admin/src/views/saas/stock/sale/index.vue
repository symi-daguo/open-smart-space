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
        <el-form-item label="销售单号" prop="orderNo">
          <el-input
            v-model="queryParams.orderNo"
            placeholder="XSyyyyMMdd"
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
              v-for="(item, key) in STOCK_SALE_STATUS"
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
            v-hasPermi="['saas:stock:sale:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新建销售单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 张销售单
          <span class="sub-hint">出库即扣库存；赠品行金额为 0，但同样扣数量</span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="销售单" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.orderNo }}</div>
            <div class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="客户 / 地址" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="cell-main">{{ row.customerName || '—' }}</div>
            <div class="cell-sub">{{ row.receiveAddress || '未填收货地址' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.warehouseName || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || STOCK_SALE_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="行 / 数量" width="100" align="center">
          <template #default="{ row }">
            <span class="num">{{ row.itemCount || 0 }} 行 / {{ row.totalQty || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="实收金额" width="140" align="right">
          <template #default="{ row }">
            <div class="cell-main num">￥{{ money(row.actualAmount) }}</div>
            <div v-if="Number(row.discountAmount || 0) > 0" class="cell-sub">
              原价 {{ money(row.totalAmount) }} · 优惠 {{ money(row.discountAmount) }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="销售员" width="110">
          <template #default="{ row }">{{ row.salesmanName || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="240" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm(row.id)"
              v-hasPermi="['saas:stock:sale:update']"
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
              v-hasPermi="['saas:stock:sale:submit']"
            >
              提交
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="success"
              :disabled="!!actingId"
              @click="openShip(row.id)"
              v-hasPermi="['saas:stock:sale:ship']"
            >
              出库
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="danger"
              :loading="actingId === row.id"
              :disabled="!!actingId"
              @click="handleCancel(row)"
              v-hasPermi="['saas:stock:sale:cancel']"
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

    <SaleForm ref="saleFormRef" @success="getList" />
    <ShipForm ref="shipFormRef" type="sale" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  cancelStockSale,
  getStockSalePage,
  getWarehouseSimpleList,
  submitStockSale,
  STOCK_SALE_STATUS,
  type StockSaleVO
} from '@/api/saas/stock'
import SaleForm from './Form.vue'
import ShipForm from '../ShipForm.vue'

defineOptions({ name: 'SaasStockSale' })

useTitle('销售单')

const message = useMessage()

const loading = ref(true)
const list = ref<StockSaleVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const warehouseList = ref<any[]>([])

const route = useRoute()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  orderNo: undefined as string | undefined,
  warehouseId: undefined as number | undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getStockSalePage(queryParams)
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
  queryParams.orderNo = undefined
  queryParams.warehouseId = undefined
  queryParams.status = undefined
  handleQuery()
}

const statusTag = (status: number) => STOCK_SALE_STATUS[status]?.type || 'info'
const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))

const saleFormRef = ref()
const shipFormRef = ref()
/** 正在提交的行：非空时禁用所有行级动作，避免连点触发第二次状态流转 */
const actingId = ref<number>()

const openForm = (id?: number, readonly = false) => {
  saleFormRef.value?.open(id, readonly)
}

const openShip = (id: number) => {
  shipFormRef.value?.open(id)
}

const handleSubmit = async (row: StockSaleVO) => {
  await message.confirm(`提交销售单「${row.orderNo}」到待出库？提交后不能再改明细。`)
  // 连点两次：第一次已改成待出库，第二次会被状态机拒绝并弹红框，所以按钮期间全禁用
  actingId.value = row.id
  try {
    await submitStockSale(row.id)
    message.success('已提交，等待出库')
    await getList()
  } finally {
    actingId.value = undefined
  }
}

const handleCancel = async (row: StockSaleVO) => {
  await message.delConfirm(`作废销售单「${row.orderNo}」？作废不会动库存，单据保留可查。`)
  actingId.value = row.id
  try {
    await cancelStockSale(row.id)
    message.success('已作废')
    await getList()
  } finally {
    actingId.value = undefined
  }
}

onMounted(async () => {
  // 工作台待办「待出库销售单」直达：?status=2 落地即筛选
  if (route.query.status != null && route.query.status !== '') {
    queryParams.status = Number(route.query.status)
  }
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
