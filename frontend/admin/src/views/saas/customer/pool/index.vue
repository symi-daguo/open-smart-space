<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="pool-page">
    <!-- 池子概览：公海有多少、今天新进来多少，决定要不要催业务员捞 -->
    <div class="stat-row">
      <div v-for="s in statCards" :key="s.key" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.count }}</div>
        <div class="stat-bar" :style="{ background: s.color }"></div>
      </div>
    </div>

    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="关键字" prop="keyword">
          <el-input
            v-model="queryParams.keyword"
            placeholder="名称 / 手机号 / 编号 / 公司名"
            clearable
            class="!w-260px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="省市区" prop="regionCode">
          <el-input
            v-model="queryParams.regionCode"
            placeholder="区划编码"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            :disabled="selectedIds.length === 0"
            :loading="claiming"
            @click="handleClaim"
            v-hasPermi="['saas:customer:pool:claim']"
          >
            <Icon icon="ep:download" class="mr-5px" /> 捞取选中（{{ selectedIds.length }}）
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-table
        v-loading="loading"
        :data="list"
        class="saas-table"
        row-key="id"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column label="客户" min-width="220">
          <template #default="{ row }">
            <div class="cell-main">
              {{ row.name }}
              <!-- 反复被退回的客户要提示：不是没人要，是难啃，接手前先有心理准备 -->
              <el-tag v-if="row.reclaimCount > 0" type="warning" effect="plain" size="small" class="reclaim-tag">
                已回收 {{ row.reclaimCount }} 次
              </el-tag>
            </div>
            <div class="cell-sub">
              {{ row.customerNo }}<span v-if="row.companyName"> · {{ row.companyName }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="项目名称" prop="projectName" width="260" show-overflow-tooltip />
        <el-table-column label="联系电话" prop="phone" width="132" class-name="tabular-nums" />
        <el-table-column label="面积 / 户型" width="128">
          <template #default="{ row }">
            <span class="tabular-nums">{{ row.areaSize != null ? Number(row.areaSize).toFixed(2) : '-' }}</span>
            <span class="unit-txt">㎡</span>
            <span v-if="row.houseType" class="house-txt">{{ row.houseType }}</span>
          </template>
        </el-table-column>
        <!-- 「进入公海」= 最近一次退回公海的时间；从未退回过（直接落公海的）
             显示创建时间，并用 tooltip 说清楚，否则这一列和列名对不上 -->
        <el-table-column label="进入公海" width="150" class-name="tabular-nums">
          <template #default="{ row }">
            <el-tooltip
              v-if="row.createTime || row.releaseTime"
              :content="row.releaseTime ? '退回公海的时间' : '未退回过，显示创建时间'"
              placement="top"
            >
              <span :class="{ 'fallback-time': !row.releaseTime }">
                {{ formatDate(row.releaseTime || row.createTime, 'YYYY-MM-DD HH:mm') }}
              </span>
            </el-tooltip>
            <span v-else>-</span>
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
import { PALETTE } from '@/styles/palette'
import { ref, reactive, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import {
  getCustomerPoolPage,
  getCustomerPoolStat,
  claimCustomers,
  type CustomerPoolStatVO
} from '@/api/saas/customer'

defineOptions({ name: 'SaasCustomerPool' })

const message = useMessage()

const loading = ref(true)
const claiming = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const selectedIds = ref<number[]>([])

const poolStat = ref<CustomerPoolStatVO>({
  poolCount: 0,
  privateCount: 0,
  myCount: 0,
  unassignedToday: 0
})

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: undefined as string | undefined,
  regionCode: undefined as string | undefined
})

const statCards = computed(() => [
  { key: 'pool', label: '公海客户', count: poolStat.value.poolCount ?? 0, color: `linear-gradient(90deg,${PALETTE['2157ac']},${PALETTE['2e6bd6']})` },
  { key: 'today', label: '今日新进公海', count: poolStat.value.unassignedToday ?? 0, color: PALETTE['f59e0b'] },
  { key: 'private', label: '已分配（私海）', count: poolStat.value.privateCount ?? 0, color: PALETTE['0fa99a'] },
  { key: 'mine', label: '我的客户', count: poolStat.value.myCount ?? 0, color: PALETTE['8a8a9e'] }
])

const getList = async () => {
  loading.value = true
  try {
    const data = await getCustomerPoolPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const getStat = async () => {
  poolStat.value = (await getCustomerPoolStat().catch(() => poolStat.value)) || poolStat.value
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.keyword = undefined
  queryParams.regionCode = undefined
  handleQuery()
}

const handleSelectionChange = (rows: any[]) => {
  selectedIds.value = rows.map((r) => r.id)
}

/**
 * 捞取
 *
 * 服务端逐条校验公海状态：别人刚捞走的会落到 failed 里。
 * 这里必须把失败原因显示出来，否则业务员会以为「点了没反应」。
 */
const handleClaim = async () => {
  if (selectedIds.value.length === 0) {
    message.warning('请先勾选要捞取的客户')
    return
  }
  claiming.value = true
  try {
    const result = await claimCustomers(selectedIds.value)
    if (result?.failed > 0) {
      const first = (result.details || []).slice(0, 3).join('；')
      message.warning(`捞取成功 ${result.success} 条，失败 ${result.failed} 条：${first}`)
    } else {
      message.success(`成功捞取 ${result?.success ?? 0} 个客户，已进入「我的客户」`)
    }
    selectedIds.value = []
    await getList()
    getStat()
  } finally {
    claiming.value = false
  }
}

onMounted(() => {
  getList()
  getStat()
})
</script>

<style lang="scss" scoped>
.pool-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ============ 顶部统计条 ============ */
.stat-row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
}

.stat-card {
  position: relative;
  padding: 16px 24px 16px;
  background: var(--container-bg, var(--color-palette-ffffff));
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 12px;
  overflow: hidden;
}

.stat-label {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-bottom: 8px;
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.stat-bar {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  border-radius: 12px 0 0 12px;
}

/* ============ 表格单元格 ============ */
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
  display: flex;
  align-items: center;
  gap: 8px;
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.reclaim-tag {
  flex-shrink: 0;
}

.unit-txt {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-left: 4px;
}

/* 回退显示创建时间时弱化一下，和真实的「进入公海」时间区分开 */
.fallback-time {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  border-bottom: 1px dashed var(--border-base, var(--color-palette-e8e8ef));
  cursor: help;
}

.house-txt {
  display: inline-block;
  margin-left: 8px;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  background: var(--surface-subtle);
  border-radius: 4px;
  padding: 0 4px;
}
</style>
