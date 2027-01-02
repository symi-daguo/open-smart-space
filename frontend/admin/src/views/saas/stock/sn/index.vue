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
        label-width="72px"
      >
        <el-form-item label="SN 码" prop="snCode">
          <el-input
            v-model="queryParams.snCode"
            placeholder="支持模糊，扫码枪直接扫"
            clearable
            class="!w-220px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="产品" prop="productId">
          <el-select
            v-model="queryParams.productId"
            placeholder="全部产品"
            clearable
            filterable
            remote
            :remote-method="searchProduct"
            :loading="productLoading"
            class="!w-220px"
          >
            <el-option
              v-for="p in productList"
              :key="p.id"
              :label="`${p.name}${p.model ? ' · ' + p.model : ''}`"
              :value="p.id"
            />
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
              v-for="(item, key) in STOCK_SN_STATUS"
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
            @click="inboundRef?.open()"
            v-hasPermi="['saas:stock:sn:inbound']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 扫码入库
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 条 SN 台账
          <span class="sub-hint">点「追溯」看一个 SN 的完整流转：入库 → 出库 → 客户/项目</span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="SN 码" min-width="200">
          <template #default="{ row }">
            <div class="cell-main mono">{{ row.snCode }}</div>
            <div class="cell-sub">{{ row.batchNo ? '批次 ' + row.batchNo : '不分批次' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="产品" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="cell-main">{{ row.productName || '#' + row.productId }}</div>
            <div class="cell-sub">{{ row.productModel || '无型号' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.warehouseName || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || STOCK_SN_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="入库" min-width="170">
          <template #default="{ row }">
            <div class="cell-main">{{ row.inBizNo || '—' }}</div>
            <div class="cell-sub">
              {{ row.inTime ? formatDate(row.inTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="出库" min-width="170">
          <template #default="{ row }">
            <div class="cell-main">{{ row.outBizNo || '未出库' }}</div>
            <div class="cell-sub">
              {{ row.outTime ? formatDate(row.outTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="去向" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.customerName">客户：{{ row.customerName }}</span>
            <span v-else-if="row.projectName">项目：{{ row.projectName }}</span>
            <span v-else class="cell-sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openTrace(row.snCode)">追溯</el-button>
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

    <!-- 追溯抽屉：按时间轴还原一个 SN 的流转 -->
    <el-drawer v-model="traceVisible" title="SN 追溯" size="460px" append-to-body>
      <div v-loading="traceLoading">
        <template v-if="trace">
          <div class="trace-head">
            <div class="mono sn">{{ trace.sn.snCode }}</div>
            <el-tag :type="statusTag(trace.sn.status)" effect="light" round>
              {{ trace.sn.statusLabel }}
            </el-tag>
          </div>
          <el-descriptions :column="1" size="small" border>
            <el-descriptions-item label="产品">
              {{ trace.sn.productName || '#' + trace.sn.productId }}
              {{ trace.sn.productModel ? ' · ' + trace.sn.productModel : '' }}
            </el-descriptions-item>
            <el-descriptions-item label="仓库">{{ trace.sn.warehouseName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="批次">{{ trace.sn.batchNo || '不分批次' }}</el-descriptions-item>
          </el-descriptions>
          <el-timeline class="trace-timeline">
            <el-timeline-item
              v-for="(node, index) in trace.nodes"
              :key="index"
              :timestamp="node.time"
              placement="top"
              :type="index === trace.nodes.length - 1 ? 'primary' : 'success'"
            >
              <div class="node-title">{{ node.title }}</div>
              <div v-if="node.bizNo" class="cell-sub">单据：{{ node.bizNo }}</div>
              <div v-if="node.detail" class="cell-sub">{{ node.detail }}</div>
            </el-timeline-item>
          </el-timeline>
        </template>
      </div>
    </el-drawer>

    <InboundForm ref="inboundRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getProductSimpleList } from '@/api/saas/product'
import {
  getStockSnPage,
  getWarehouseSimpleList,
  traceStockSn,
  STOCK_SN_STATUS,
  type StockSnTraceVO,
  type StockSnVO
} from '@/api/saas/stock'
import InboundForm from './InboundForm.vue'

defineOptions({ name: 'SaasStockSn' })

useTitle('SN 日志')

const loading = ref(true)
const list = ref<StockSnVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])
const productLoading = ref(false)
const inboundRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  snCode: undefined as string | undefined,
  productId: undefined as number | undefined,
  warehouseId: undefined as number | undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getStockSnPage(queryParams)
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
  queryParams.snCode = undefined
  queryParams.productId = undefined
  queryParams.warehouseId = undefined
  queryParams.status = undefined
  handleQuery()
}

const statusTag = (status: number) => STOCK_SN_STATUS[status]?.type || 'info'

// ============ 追溯 ============

const traceVisible = ref(false)
const traceLoading = ref(false)
const trace = ref<StockSnTraceVO | null>(null)

const openTrace = async (snCode: string) => {
  traceVisible.value = true
  traceLoading.value = true
  trace.value = null
  try {
    trace.value = (await traceStockSn(snCode)) as StockSnTraceVO
  } finally {
    traceLoading.value = false
  }
}

/** 远程搜索产品：服务端按「常用 + id 升序」截断，本地拉 500 条永远看不到新产品 */
const searchProduct = async (keyword: string) => {
  productLoading.value = true
  try {
    productList.value = (await getProductSimpleList({ keyword, limit: 50 })) || []
  } finally {
    productLoading.value = false
  }
}

onMounted(async () => {
  await getList()
  const [warehouses, products] = await Promise.all([
    getWarehouseSimpleList(),
    getProductSimpleList({ limit: 50 })
  ])
  warehouseList.value = warehouses || []
  productList.value = products || []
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

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.trace-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;

  .sn {
    font-size: 15px;
    font-weight: 600;
    color: var(--text-primary, var(--color-palette-17407f));
  }
}

.trace-timeline {
  margin-top: 16px;
  padding-left: 4px;
}

.node-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}
</style>
