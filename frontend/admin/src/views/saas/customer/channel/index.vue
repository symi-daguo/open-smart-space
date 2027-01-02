<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="channel-page">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="渠道客户：哪个渠道来的客户更值钱"
      description="上方只统计已归属渠道的客户（客户数 / 签约数 / 成交金额 / 转化率），未分配渠道的客户不计入合计；点卡片即可看该渠道下的客户明细。成交金额口径：签约客户名下方案最终金额之和。"
    />

    <!-- 合计条：先给一个总量，再看单渠道时才知道「这个渠道占了多少」 -->
    <div class="total-row">
      <div class="total-item">
        <span class="total-label">已归属渠道的客户</span>
        <span class="total-value">{{ summary.customerCount }}</span>
      </div>
      <div class="total-item">
        <span class="total-label">签约客户</span>
        <span class="total-value">{{ summary.dealCount }}</span>
      </div>
      <div class="total-item">
        <span class="total-label">成交金额</span>
        <span class="total-value">￥{{ money(summary.dealAmount) }}</span>
      </div>
      <div class="total-item">
        <span class="total-label">整体转化率</span>
        <span class="total-value">{{ percent(summary.conversionRate) }}</span>
      </div>
      <div class="total-actions">
        <el-button @click="loadStat">
          <Icon icon="ep:refresh" class="mr-5px" /> 刷新
        </el-button>
        <el-button plain @click="manageRef?.open()" v-hasPermi="['saas:customer:channel:create']">
          <Icon icon="ep:setting" class="mr-5px" /> 管理渠道
        </el-button>
      </div>
    </div>

    <ChannelStatCards
      :stat-list="statList"
      :active-channel-id="queryParams.channelId"
      :loading="statLoading"
      @pick="pickChannel"
    />

    <!-- 该渠道下的客户 -->
    <ContentWrap>
      <div class="toolbar-row">
        <span class="sub-hint">
          {{ queryParams.channelId ? `渠道「${currentChannelName}」下的客户` : '全部客户（含未分配渠道）' }}
          <el-button v-if="queryParams.channelId" link type="primary" @click="pickChannel(undefined)">
            查看全部
          </el-button>
        </span>
        <el-input
          v-model="queryParams.name"
          placeholder="客户姓名"
          clearable
          class="!w-200px"
          @keyup.enter="handleQuery"
        >
          <template #append>
            <el-button @click="handleQuery"><Icon icon="ep:search" /></el-button>
          </template>
        </el-input>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="客户" min-width="170">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div class="cell-sub">
              {{ row.customerNo }}<span v-if="row.projectName"> · {{ row.projectName }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="联系电话" prop="phone" width="130" class-name="tabular-nums" />
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="CUSTOMER_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ CUSTOMER_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="归属人" width="110">
          <template #default="{ row }">
            <span v-if="row.ownerName">{{ row.ownerName }}</span>
            <span v-else class="muted">未分配</span>
          </template>
        </el-table-column>
        <el-table-column label="房屋面积" width="110" class-name="tabular-nums">
          <template #default="{ row }">
            <span v-if="row.areaSize != null">{{ Number(row.areaSize).toFixed(2) }} ㎡</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160" align="center">
          <template #default="{ row }">
            <span v-if="row.createTime" class="tabular-nums">
              {{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}
            </span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <template #empty>
<TableEmptyState>
          <el-empty :description="queryParams.channelId ? '该渠道下还没有客户' : '还没有客户'" />
        </TableEmptyState>
</template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <ChannelManageDialog ref="manageRef" @success="refreshAll" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  CUSTOMER_STATUS,
  getCustomerPage,
  getCustomerChannelStat,
  type CustomerChannelStatVO
} from '@/api/saas/customer'
import ChannelManageDialog from './ChannelManageDialog.vue'
import ChannelStatCards from './ChannelStatCards.vue'

defineOptions({ name: 'SaasCustomerChannel' })

useTitle('渠道客户')

const loading = ref(false)
const statLoading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const statList = ref<CustomerChannelStatVO[]>([])
const manageRef = ref<InstanceType<typeof ChannelManageDialog>>()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  channelId: undefined as number | undefined
})

/** 当前选中渠道的名字，用在列表标题上（不选渠道时为空） */
const currentChannelName = computed(
  () => statList.value.find((s) => s.channelId === queryParams.channelId)?.channelName || ''
)

/**
 * 合计条
 *
 * 转化率在这里重新算一次（sum 成交 / sum 客户），不是把各渠道转化率求平均 ——
 * 平均转化率会被只有 1 个客户的小渠道严重带偏（1/1=100% 与 10/100=10% 平均成 55%）。
 */
const summary = computed(() => {
  let customerCount = 0
  let dealCount = 0
  let dealAmount = 0
  for (const s of statList.value) {
    customerCount += s.customerCount || 0
    dealCount += s.dealCount || 0
    dealAmount += Number(s.dealAmount || 0)
  }
  return {
    customerCount,
    dealCount,
    dealAmount,
    conversionRate: customerCount > 0 ? dealCount / customerCount : 0
  }
})

const money = (value?: number | string) => {
  const num = Number(value || 0)
  if (!num) return '0'
  return num >= 10000 ? `${(num / 10000).toFixed(2)} 万` : num.toFixed(2)
}

const percent = (rate?: number) => `${((rate || 0) * 100).toFixed(1)}%`

const loadStat = async () => {
  statLoading.value = true
  try {
    statList.value = (await getCustomerChannelStat()) || []
  } finally {
    statLoading.value = false
  }
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getCustomerPage(queryParams)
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

/** 点卡片切换渠道筛选；再点一次同一张卡取消（与客户列表的统计卡交互一致） */
const pickChannel = (channelId?: number) => {
  queryParams.channelId = queryParams.channelId === channelId ? undefined : channelId
  queryParams.pageNo = 1
  getList()
}

const refreshAll = () => {
  loadStat()
  getList()
}

onMounted(() => {
  loadStat()
  getList()
})
</script>

<style lang="scss" scoped>
.channel-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ============ 合计条 ============ */
.total-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 24px;
  padding: 16px 24px;
  background: var(--container-bg, var(--color-palette-ffffff));
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 12px;
}

.total-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.total-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.total-value {
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.total-actions {
  margin-left: auto;
  display: flex;
  gap: 8px;
}

/* ============ 表格 ============ */
.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.sub-hint {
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

.muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
