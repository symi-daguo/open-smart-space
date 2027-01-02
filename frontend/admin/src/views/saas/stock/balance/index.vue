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
          <el-select v-model="queryParams.warehouseId" placeholder="全部仓库" clearable class="!w-180px">
            <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="产品" prop="productId">
          <el-select
            v-model="queryParams.productId"
            placeholder="全部产品"
            filterable
            clearable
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
        <el-form-item label="只看预警">
          <el-switch v-model="queryParams.warningOnly" @change="handleQuery" />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
        <el-form-item>
          <el-button type="success" plain @click="openChange('IN')" v-hasPermi="['saas:stock:in']">
            <Icon icon="ep:download" class="mr-5px" /> 入库
          </el-button>
          <el-button type="warning" plain @click="openChange('OUT')" v-hasPermi="['saas:stock:out']">
            <Icon icon="ep:upload" class="mr-5px" /> 出库
          </el-button>
          <el-button plain @click="openChange('TRANSFER')" v-hasPermi="['saas:stock:transfer']">
            <Icon icon="ep:sort" class="mr-5px" /> 调拨
          </el-button>
          <el-button type="danger" plain @click="openChange('PICKOUT')" v-hasPermi="['saas:stock:pickout']">
            <Icon icon="ep:takeaway-box" class="mr-5px" /> 领料
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- 资金占用：钱压在哪些货上，一眼看出大头 -->
    <ContentWrap v-if="capitalList.length">
      <div class="capital-head">
        <div>
          <div class="capital-title">库存资金占用</div>
          <div class="capital-sub">
            共 <b>{{ capitalList.length }}</b> 个产品占用
            <b>¥{{ money(capitalTotal) }}</b>
          </div>
        </div>
        <div class="capital-warning" v-if="warningList.length">
          {{ warningList.length }} 个产品低于预警线
        </div>
      </div>
      <div class="capital-bars">
        <div v-for="item in capitalTop" :key="item.productId" class="capital-row">
          <div class="capital-name" :title="item.productName">
            {{ item.productName || '产品 #' + item.productId }}
          </div>
          <div class="capital-track">
            <div class="capital-fill" :style="{ width: barWidth(item.percent) }"></div>
          </div>
          <div class="capital-percent">{{ item.percent }}%</div>
          <div class="capital-amount">¥{{ money(item.amount) }}</div>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 条库存记录
          <span class="sub-hint">可用量 = 现存数量 − 锁定数量，出库以可用量为准</span>
          <span v-if="pageDiffCount > 0" class="diff-alert">
            本页 {{ pageDiffCount }} 行账实不符，差异列已标红
          </span>
        </div>
        <el-button plain size="small" :loading="checking" @click="handleCheck">
          <Icon icon="ep:checked" class="mr-5px" /> 账实核对
        </el-button>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="产品" min-width="220">
          <template #default="{ row }">
            <div class="cell-main">{{ row.productName || '产品 #' + row.productId }}</div>
            <div class="cell-sub">
              {{ row.productModel || '—' }} · 批次 {{ row.batchNo || '不分批次' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <!-- 同流水页：仓库被删后取不到名字，不显示裸雪花 ID -->
            <span :class="{ 'text-muted': !row.warehouseName }">
              {{ row.warehouseName || '已删除仓库' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="现存数量" width="130" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span :class="{ 'qty-low': row.warning }">{{ row.quantity }}</span>
            <el-tag v-if="row.warning" size="small" type="danger" class="ml-6px">低库存</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="锁定" width="80" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.lockedQty }}</span>
          </template>
        </el-table-column>
        <el-table-column label="可用量" width="90" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="qty-available">{{ row.availableQty }}</span>
          </template>
        </el-table-column>
        <el-table-column label="成本价" width="104" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="price-cost">¥{{ money(row.costPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="占用资金" width="120" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span>¥{{ money(row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="流水汇总" width="110" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.flowQty ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="差异" width="100" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span :class="row.diff ? 'diff-bad' : 'cell-sub'">
              {{ row.diff ? (row.diffQty > 0 ? '+' : '') + row.diffQty : 0 }}
            </span>
            <el-tag v-if="row.diff" size="small" type="danger" class="ml-4px">不符</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="预警线" width="90" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span>{{ row.alarmQty ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170" align="center">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.updateTime ? formatDate(row.updateTime, 'YYYY-MM-DD HH:mm') : '—' }}</span>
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

    <StockChangeForm ref="changeFormRef" @success="refreshAll" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getProductSimpleList } from '@/api/saas/product'
import {
  getBalancePage,
  getBalanceCheck,
  getWarningList,
  getCapitalOccupation,
  getWarehouseSimpleList,
  type StockBalanceVO,
  type StockCapitalVO
} from '@/api/saas/stock'
import StockChangeForm from '../StockChangeForm.vue'

defineOptions({ name: 'SaasStockBalance' })

useTitle('库存余额')

const message = useMessage()

const loading = ref(true)
const checking = ref(false)
const list = ref<StockBalanceVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const changeFormRef = ref()

const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])
const capitalList = ref<StockCapitalVO[]>([])
const warningList = ref<StockBalanceVO[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  warehouseId: undefined as number | undefined,
  productId: undefined as number | undefined,
  warningOnly: false
})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

/** 本页有几行账实不符：只反映当前页，全量核对走「账实核对」按钮 */
const pageDiffCount = computed(() => list.value.filter((row) => row.diff).length)

/**
 * 全量账实核对
 *
 * 为什么要有这个按钮：差异列只能看到当前页，而客户发现「总数对不上」时，
 * 需要的是「一共几行不对、差多少」。后端一次全量比对返回汇总 + 差异行。
 */
const handleCheck = async () => {
  checking.value = true
  try {
    const data = await getBalanceCheck({
      warehouseId: queryParams.warehouseId,
      productId: queryParams.productId
    })
    const mismatch = Number(data.mismatchCount || 0)
    const flowOnly = Number(data.flowOnlyCount || 0)
    if (mismatch === 0 && flowOnly === 0) {
      message.success(`账实一致：核对 ${data.balanceCount} 行，没有差异`)
      return
    }
    const parts = [`核对 ${data.balanceCount} 行`]
    if (mismatch > 0) {
      parts.push(`${mismatch} 行账实不符，差异合计 ${data.diffTotal}`)
    }
    if (flowOnly > 0) {
      parts.push(`${flowOnly} 组有流水但没有余额行`)
    }
    message.warning(parts.join('；') + '。差异行已在列表中标红')
    await getList()
  } finally {
    checking.value = false
  }
}

const capitalTotal = computed(() =>
  capitalList.value.reduce((sum, item) => sum + Number(item.amount || 0), 0)
)

/** 只展示前 8 个大头，剩下的都是长尾，列出来反而看不清重点 */
const capitalTop = computed(() => capitalList.value.slice(0, 8))

/** 百分比直接当宽度用，但最小值给 2%，否则 0.1% 的行会看不见 */
const barWidth = (percent: any) => `${Math.max(Number(percent || 0), 2)}%`

const getList = async () => {
  loading.value = true
  try {
    const data = await getBalancePage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const loadCapital = async () => {
  capitalList.value = (await getCapitalOccupation()) || []
}

const loadWarning = async () => {
  warningList.value = (await getWarningList()) || []
}

const refreshAll = async () => {
  await Promise.all([getList(), loadCapital(), loadWarning()])
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.warehouseId = undefined
  queryParams.productId = undefined
  queryParams.warningOnly = false
  handleQuery()
}

const openChange = (type: 'IN' | 'OUT' | 'TRANSFER' | 'PICKOUT') => {
  changeFormRef.value.open(type)
}

onMounted(async () => {
  await Promise.all([
    refreshAll(),
    getWarehouseSimpleList().then((d) => (warehouseList.value = d || [])),
    getProductSimpleList().then((d) => (productList.value = d || []))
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

.qty-low {
  color: var(--danger-text);
  font-weight: 600;
}

.qty-available {
  font-weight: 600;
  color: var(--success-text);
}

.diff-bad {
  color: var(--danger-text);
  font-weight: 600;
}

.diff-alert {
  margin-left: 12px;
  font-size: 12px;
  color: var(--danger-text);
}

.price-cost {
  color: var(--warning-text);
}

/* ---- 资金占用 ---- */
.capital-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
}

.capital-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.capital-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.capital-warning {
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  color: var(--danger-text);
  background: var(--state-danger-bg);
}

.capital-bars {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.capital-row {
  display: grid;
  grid-template-columns: 200px 1fr 56px 110px;
  align-items: center;
  gap: 12px;
  font-size: 12px;
}

.capital-name {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  color: var(--text-primary, var(--color-palette-17407f));
}

.capital-track {
  height: 8px;
  border-radius: 999px;
  background: var(--surface-subtle);
  overflow: hidden;
}

.capital-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, var(--color-palette-2157ac), var(--color-palette-2e6bd6));
}

.capital-percent {
  text-align: right;
  font-variant-numeric: tabular-nums;
  color: var(--text-primary, var(--color-palette-17407f));
  font-weight: 600;
}

.capital-amount {
  text-align: right;
  font-variant-numeric: tabular-nums;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
