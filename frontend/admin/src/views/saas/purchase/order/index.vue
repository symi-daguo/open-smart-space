<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="order-page">
    <!-- 顶部统计卡：数据来自 /statistics，不受分页影响 -->
    <div class="stat-row">
      <div
        v-for="s in statCards"
        :key="s.status"
        class="stat-card"
        :class="{ 'is-active': queryParams.status === s.status }"
        @click="handleStatClick(s.status)"
      >
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.count }} <span class="unit">单</span></div>
        <div class="stat-amount">¥{{ fmt(s.amount) }}</div>
        <div class="stat-bar" :style="{ background: s.color }"></div>
      </div>
    </div>

    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="单号" prop="orderNo">
          <el-input
            v-model="queryParams.orderNo"
            placeholder="CG..."
            clearable
            class="!w-190px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="供应商" prop="supplierId">
          <el-select
            v-model="queryParams.supplierId"
            placeholder="全部"
            clearable
            filterable
            class="!w-220px"
          >
            <el-option v-for="s in supplierOptions" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in ORDER_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="创建时间">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            class="!w-260px"
            @change="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm()" v-hasPermi="['saas:purchase-order:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建采购单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="单号" prop="orderNo" width="150" class-name="tabular-nums" />
        <el-table-column label="供应商" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.supplierName || '—' }}</template>
        </el-table-column>
        <el-table-column label="明细" width="90" align="center">
          <template #default="{ row }">
            <span class="text-muted">{{ row.itemCount ?? 0 }} 项</span>
          </template>
        </el-table-column>
        <el-table-column label="采购金额" width="140" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="amount">¥{{ fmt(row.totalAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="预计到货" width="120" align="center">
          <template #default="{ row }">{{ row.expectDate || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="ORDER_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ ORDER_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="150" class-name="tabular-nums">
          <template #default="{ row }">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="primary"
              @click="openForm(row.id)"
              v-hasPermi="['saas:purchase-order:update']"
            >
              编辑
            </el-button>
            <el-dropdown @command="(cmd: number) => handleStatus(row, cmd)">
              <el-button link type="primary">
                状态<Icon icon="ep:arrow-down" class="ml-2px" />
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="row.status === 1" :command="2" v-hasPermi="['saas:purchase-order:submit']">
                    提交审核
                  </el-dropdown-item>
                  <el-dropdown-item v-if="row.status === 2" :command="3" v-hasPermi="['saas:purchase-order:approve']">
                    审核通过
                  </el-dropdown-item>
                  <el-dropdown-item v-if="row.status === 3" :command="4" v-hasPermi="['saas:purchase-order:instock']">
                    标记入库
                  </el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.status === 1 || row.status === 2 || row.status === 3"
                    :command="5"
                    divided
                    v-hasPermi="['saas:purchase-order:cancel']"
                  >
                    取消采购单
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:purchase-order:delete']"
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

    <OrderForm ref="formRef" @success="refresh" />
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { ref, reactive, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  ORDER_STATUS,
  getOrderPage,
  deleteOrder,
  updateOrderStatus,
  getOrderStatistics,
  getSupplierSimpleList
} from '@/api/saas/purchase'
import OrderForm from './OrderForm.vue'

defineOptions({ name: 'SaasPurchaseOrder' })

useTitle('采购管理')

const message = useMessage()
const route = useRoute()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const formRef = ref()
const supplierOptions = ref<any[]>([])
const dateRange = ref<any>()
const statistics = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  orderNo: undefined,
  supplierId: undefined as number | undefined,
  status: undefined as number | undefined
})

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

/** 4 张卡：草稿 / 待审核 / 已审核 / 已入库，金额口径与列表列一致 */
const statCards = computed(() => {
  const colorOf: Record<number, string> = {
    1: PALETTE['8a8a9e'],
    2: PALETTE['f59e0b'],
    3: PALETTE['0fa99a'],
    4: `linear-gradient(90deg,${PALETTE['2157ac']},${PALETTE['2e6bd6']})`
  }
  return [1, 2, 3, 4].map((status) => {
    const row = statistics.value.find((x) => Number(x.status) === status) || {}
    return {
      status,
      label: ORDER_STATUS[status]?.label || '未知',
      count: Number(row.count || 0),
      amount: row.amount,
      color: colorOf[status]
    }
  })
})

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
    const data = await getOrderPage(buildParams())
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const getStats = async () => {
  statistics.value = (await getOrderStatistics()) || []
}

/** 列表 + 统计一起刷，避免删完单统计卡还是旧数字 */
const refresh = async () => {
  await Promise.all([getList(), getStats()])
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.orderNo = undefined
  queryParams.supplierId = undefined
  queryParams.status = undefined
  dateRange.value = undefined
  handleQuery()
}

const handleStatClick = (status: number) => {
  queryParams.status = queryParams.status === status ? undefined : status
  handleQuery()
}

const openForm = (id?: number) => {
  formRef.value.open(id)
}

const handleStatus = async (row: any, status: number) => {
  const label = ORDER_STATUS[status]?.label || '变更'
  const tips: Record<number, string> = {
    2: '提交后进入待审核，审核前仍可修改。',
    3: '审核通过后不能再修改单据，请确认明细与金额无误。',
    4:
      '标记入库会把货真正记进库存：按明细逐行入库、写库存流水（来源为本采购单）、' +
      '回写已收数量，入库后单据不能再取消。请确认货已到仓。',
    5: '取消后单据不可恢复，已入库的单据不能取消。'
  }
  await message.confirm(`确定把采购单「${row.orderNo}」${label}吗？${tips[status] || ''}`)
  await updateOrderStatus(row.id, status)
  message.success(`已${label}`)
  await refresh()
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除采购单「${row.orderNo}」吗？单据下的明细会一并删除。`)
  await deleteOrder(row.id)
  message.success('删除成功')
  await refresh()
}

onMounted(async () => {
  // 从库存流水点「来源单号」跳过来时带 orderNo，直接按单号过滤，
  // 落地就能看到那张采购单，不用再手输一遍单号
  const orderNo = route.query.orderNo
  if (typeof orderNo === 'string' && orderNo) {
    queryParams.orderNo = orderNo
  }
  // 工作台待办「待入库采购单」直达：?status=3 落地即筛选
  if (route.query.status != null && route.query.status !== '') {
    queryParams.status = Number(route.query.status)
  }
  refresh()
  supplierOptions.value = (await getSupplierSimpleList()) || []
})
</script>

<style lang="scss" scoped>
.order-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;

  @media (max-width: 900px) {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.stat-card {
  position: relative;
  padding: 16px 16px 16px;
  background: var(--surface-card);
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
  overflow: hidden;

  &:hover {
    border-color: var(--el-color-primary-light-7);
    box-shadow: 0 2px 10px rgba(33, 87, 172, 0.08);
  }

  &.is-active {
    border-color: var(--color-palette-2157ac);
  }

  .stat-label {
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  .stat-value {
    margin-top: 4px;
    font-size: 22px;
    font-weight: 700;
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;

    .unit {
      font-size: 12px;
      font-weight: 400;
      color: var(--text-secondary, var(--color-palette-8a8a9e));
      margin-left: 4px;
    }
  }

  .stat-amount {
    margin-top: 4px;
    font-size: 12px;
    color: var(--accent-text);
    font-variant-numeric: tabular-nums;
  }

  .stat-bar {
    position: absolute;
    left: 0;
    bottom: 0;
    width: 100%;
    height: 3px;
  }
}

.amount {
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.text-muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-size: 12px;
}
</style>
