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
        label-width="76px"
      >
        <el-form-item label="仓库" prop="warehouseId">
          <el-select v-model="queryParams.warehouseId" placeholder="全部仓库" clearable class="!w-170px">
            <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="产品" prop="productId">
          <el-select
            v-model="queryParams.productId"
            placeholder="全部产品"
            filterable
            clearable
            class="!w-210px"
          >
            <el-option
              v-for="p in productList"
              :key="p.id"
              :label="`${p.name}${p.model ? ' · ' + p.model : ''}`"
              :value="p.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="单据类型" prop="bizType">
          <el-select v-model="queryParams.bizType" placeholder="全部" clearable class="!w-130px">
            <el-option
              v-for="type in typeFilterOptions"
              :key="type.code"
              :label="type.name"
              :value="type.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="来源" prop="sourceType">
          <el-select v-model="queryParams.sourceType" placeholder="全部" clearable class="!w-130px">
            <el-option label="采购入库" :value="1" />
            <el-option label="项目领料" :value="2" />
            <el-option label="仓间调拨" :value="3" />
            <el-option label="盘点调整" :value="4" />
            <el-option label="其他" :value="5" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源单号" prop="bizNo">
          <el-input
            v-model="queryParams.bizNo"
            placeholder="采购单号 / PRJ-项目"
            clearable
            class="!w-180px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="方向" prop="direction">
          <el-select v-model="queryParams.direction" placeholder="全部" clearable class="!w-120px">
            <el-option label="入库" :value="1" />
            <el-option label="出库" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="时间" prop="createTime">
          <el-date-picker
            v-model="queryParams.createTime"
            value-format="YYYY-MM-DD HH:mm:ss"
            type="datetimerange"
            start-placeholder="开始"
            end-placeholder="结束"
            class="!w-260px"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 条流水
          <span class="sub-hint">流水只增不改：每一次进出都留痕，用于和库存余额对账</span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="时间" width="170">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="单据" width="200">
          <template #default="{ row }">
            <el-tag :type="bizTag(row.bizType)" size="small" effect="light">
              {{ row.bizTypeLabel || row.bizType }}
            </el-tag>
            <div class="cell-sub">{{ row.bizNo || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="150">
          <template #default="{ row }">
            <el-tag :type="sourceTag(row.sourceType)" size="small" effect="plain">
              {{ row.sourceTypeLabel || '手工录入' }}
            </el-tag>
            <div v-if="row.sourceType === 1 && row.bizNo" class="cell-sub">
              <el-link type="primary" :underline="false" @click="goPurchase(row.bizNo)">
                {{ row.bizNo }}
              </el-link>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="批次" width="120" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="cell-sub">{{ row.batchNo || '不分批次' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="产品" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.productName || '产品 #' + row.productId }}</div>
            <div class="cell-sub">{{ row.productModel || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" width="130">
          <template #default="{ row }">
            <!-- 仓库被删掉时后端取不到名字。这里不显示裸 ID —— 一长串雪花号对用户没有意义，
                   直接说「已删除仓库」更清楚，也顺便提示这是历史数据。 -->
            <span :class="{ 'text-muted': !row.warehouseName }">
              {{ row.warehouseName || '已删除仓库' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="数量" width="110" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span :class="row.direction === 1 ? 'qty-in' : 'qty-out'">
              {{ row.direction === 1 ? '+' : '-' }}{{ row.quantity }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="变更前" width="90" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.beforeQty ?? '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="变更后" width="90" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span>{{ row.afterQty ?? '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="单价" width="100" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="price-cost">¥{{ money(row.costPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="cell-sub">{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作人" width="96" align="center">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.creator || '—' }}</span>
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
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getProductSimpleList } from '@/api/saas/product'
import {
  getFlowPage,
  getWarehouseSimpleList,
  getInoutTypeSimpleList,
  STOCK_BIZ_TYPE,
  STOCK_SOURCE_TYPE,
  type StockFlowVO,
  type StockInoutTypeVO
} from '@/api/saas/stock'

defineOptions({ name: 'SaasStockFlow' })

useTitle('库存流水')

const router = useRouter()

const loading = ref(true)
const list = ref<StockFlowVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])
/**
 * 单据类型下拉来自后端字典（stock_inout_type），不再硬编码 4 种。
 * 没有字典权限或字典为空时退回本地常量，筛选框不会是一片空白。
 */
const inoutTypeList = ref<StockInoutTypeVO[]>([])
const typeFilterOptions = computed<{ code: string; name: string }[]>(() => {
  if (inoutTypeList.value.length) {
    return inoutTypeList.value.map((item) => ({ code: item.code, name: item.name }))
  }
  return Object.entries(STOCK_BIZ_TYPE).map(([code, value]) => ({ code, name: value.label }))
})

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  warehouseId: undefined as number | undefined,
  productId: undefined as number | undefined,
  bizType: undefined as string | undefined,
  sourceType: undefined as number | undefined,
  bizNo: undefined as string | undefined,
  direction: undefined as number | undefined,
  createTime: [] as string[]
})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const bizTag = (bizType: string) => STOCK_BIZ_TYPE[bizType as keyof typeof STOCK_BIZ_TYPE]?.type || 'info'

const sourceTag = (sourceType?: number) =>
  (sourceType && STOCK_SOURCE_TYPE[sourceType as keyof typeof STOCK_SOURCE_TYPE]?.type) || 'info'

/**
 * 跳采购单：带 orderNo 过去，采购列表页会按单号过滤
 *
 * 点的是「来源单号」而不是流水本身 —— 仓管查账时的动作是「这批货是哪张采购单进的」，
 * 所以落地页要能直接看到那张单，而不是停在流水列表上。
 */
const goPurchase = (orderNo?: string) => {
  if (!orderNo) return
  router.push({ name: 'SaasPurchaseOrder', query: { orderNo } })
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getFlowPage(queryParams)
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
  queryParams.warehouseId = undefined
  queryParams.productId = undefined
  queryParams.bizType = undefined
  queryParams.sourceType = undefined
  queryParams.bizNo = undefined
  queryParams.direction = undefined
  queryParams.createTime = []
  handleQuery()
}

onMounted(async () => {
  await Promise.all([
    getList(),
    getWarehouseSimpleList().then((d) => (warehouseList.value = d || [])),
    getProductSimpleList().then((d) => (productList.value = d || [])),
    // 类型字典要 saas:stock:inouttype:query，只有流水查询权限的账号会 403：
    // 下拉留空即可，不能因为它把整个页面挂掉
    getInoutTypeSimpleList()
      .then((d) => (inoutTypeList.value = d || []))
      .catch(() => (inoutTypeList.value = []))
  ])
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

.qty-in {
  color: var(--success-text);
  font-weight: 600;
}

.qty-out {
  color: var(--warning-text);
  font-weight: 600;
}

.price-cost {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
