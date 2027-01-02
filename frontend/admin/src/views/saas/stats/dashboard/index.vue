<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="dash-page">
    <!-- ============ 顶部说明 ============ -->
    <div class="dash-head">
      <div class="dash-head__text">
        经营数据 · {{ monthText }}
        <span class="dash-head__sub">
          收入/成本取「已记账」的收支凭证，按收付款时间归月；已冲正的凭证不计入
        </span>
      </div>
      <el-button :loading="loading" @click="loadData">
        <Icon icon="ep:refresh" class="mr-5px" /> 刷新
      </el-button>
    </div>

    <!-- ============ 一、四个大数字 ============ -->
    <div v-loading="loading" class="kpi-row">
      <div class="kpi kpi--primary">
        <div class="kpi__label">本月实收</div>
        <div class="kpi__value">¥{{ money(data.monthRevenue) }}</div>
        <div class="kpi__hint">本月支出 ¥{{ money(data.monthCost) }}</div>
      </div>
      <div class="kpi" :class="{ 'kpi--danger': isLoss }">
        <div class="kpi__label">本月收支结余</div>
        <div class="kpi__value">¥{{ money(data.monthGrossProfit) }}</div>
        <div class="kpi__hint">{{
          isLoss ? '支出高于实收，本月亏损' : '实收 − 支出（含期间费用）'
        }}</div>
      </div>
      <div class="kpi" :class="{ 'kpi--danger': isLoss }">
        <div class="kpi__label">收支结余率</div>
        <div class="kpi__value"
          >{{ rate(data.monthGrossRate) }}<span class="kpi__unit">%</span></div
        >
        <div class="kpi__hint">本月新开项目 {{ data.monthProjects }} 个</div>
      </div>
      <div class="kpi">
        <div class="kpi__label">本月签约客户</div>
        <div class="kpi__value">{{ data.monthSigned }}<span class="kpi__unit">家</span></div>
        <div class="kpi__hint">状态为「签约客户」且本月创建</div>
      </div>
    </div>

    <!-- ============ 二、待办 + 设备 ============ -->
    <div class="two-col">
      <ContentWrap>
        <div class="block-title">
          待办
          <span class="block-title__hint">跟时间无关，挂着就该被处理</span>
        </div>
        <div class="todo-list">
          <div class="todo-item">
            <span class="todo-item__name">待审核采购单</span>
            <span class="todo-item__value" :class="{ 'is-warn': data.pendingPurchase > 0 }">
              {{ data.pendingPurchase }}
            </span>
          </div>
          <div class="todo-item">
            <span class="todo-item__name">待处理售后</span>
            <span class="todo-item__value" :class="{ 'is-warn': data.pendingAftersale > 0 }">
              {{ data.pendingAftersale }}
            </span>
          </div>
          <div class="todo-item">
            <span class="todo-item__name">在库资金占用</span>
            <span class="todo-item__value">¥{{ money(data.stockValue) }}</span>
          </div>
        </div>
        <div class="todo-note">
          待处理售后 = 「未完结」工单（待派单 / 待接收 / 服务中）；售后表不可用时恒为
          0，不会挡住其他数字
        </div>
      </ContentWrap>

      <ContentWrap>
        <div class="block-title">
          设备在线
          <span class="block-title__hint">最近一次同步的快照，不是实时状态</span>
        </div>
        <div class="device-box">
          <el-progress
            type="dashboard"
            :percentage="onlineRate"
            :width="140"
            :color="rateColor"
            :stroke-width="10"
          >
            <template #default>
              <div class="device-box__pct">{{ onlineRate.toFixed(1) }}%</div>
              <div class="device-box__sub">{{ data.deviceOnline }} / {{ data.deviceTotal }}</div>
            </template>
          </el-progress>
          <div class="device-box__legend">
            <div
              ><b>{{ data.deviceOnline }}</b> 台在线</div
            >
            <div
              ><b>{{ data.deviceTotal - data.deviceOnline }}</b> 台不在线</div
            >
            <div class="device-box__tip">门店断电属常态，低于 50% 才需要看一眼</div>
          </div>
        </div>
      </ContentWrap>
    </div>

    <!-- ============ 三、近 6 个月收支趋势 ============ -->
    <ContentWrap>
      <div class="block-title">
        近 6 个月收支趋势
        <span class="block-title__hint"
          >结余为负说明当月支出高于收入；与方案页的「方案毛利率」不是一个口径</span
        >
      </div>
      <div v-loading="loading">
        <el-empty
          v-if="!loading && trendRows.length === 0"
          :image-size="80"
          description="暂无收支数据"
        />
        <!-- 用 v-if 不用 v-show：v-show 只切 display，echarts 在 display:none 的
             容器上初始化会量到宽度 0（画出来一条竖线），之后不会自己恢复。
             v-if 让组件在数据到位后才挂载，一上来拿到的就是真实宽度。 -->
        <TrendChart
          v-if="trendRows.length > 0"
          :labels="trendRows.map((row) => periodLabel(row.period))"
          :series="trendSeries"
        />
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, onMounted, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { getStatsDashboard, type StatsDashboardVO } from '@/api/saas/stats'
import { formatAmount } from '@/utils/format'
import TrendChart from '../components/TrendChart.vue'

defineOptions({ name: 'SaasStatsDashboard' })

useTitle('工作台')

const loading = ref(true)
const data = ref<StatsDashboardVO>({
  monthRevenue: 0,
  monthCost: 0,
  monthGrossProfit: 0,
  monthGrossRate: 0,
  monthSigned: 0,
  monthProjects: 0,
  pendingPurchase: 0,
  stockValue: 0,
  pendingAftersale: 0,
  deviceOnline: 0,
  deviceTotal: 0,
  trend: []
})

const money = (value?: number) =>
  formatAmount(value)

const rate = (value?: number) => Number(value ?? 0).toFixed(1)

const monthText = computed(() => {
  const now = new Date()
  return `${now.getFullYear()} 年 ${now.getMonth() + 1} 月`
})

/** 亏损不是「异常」，是事实：只换颜色，不改数字 */
const isLoss = computed(() => Number(data.value.monthGrossProfit) < 0)

const onlineRate = computed(() => {
  const total = Number(data.value.deviceTotal ?? 0)
  if (total <= 0) return 0
  return Number((((data.value.deviceOnline ?? 0) * 100) / total).toFixed(1))
})

const rateColor = computed(() => {
  if (onlineRate.value < 20) return PALETTE['f56c6c']
  if (onlineRate.value < 50) return PALETTE['e6a23c']
  return PALETTE['2157ac']
})

const trendRows = computed(() => data.value.trend ?? [])

const periodLabel = (period: string) => {
  if (!period || period.length < 7) return period
  return `${Number(period.slice(5, 7))}月`
}

const trendSeries = computed(() => [
  { name: '收入', data: trendRows.value.map((row) => Number(row.revenue ?? 0)), color: PALETTE['2157ac'] },
  { name: '支出', data: trendRows.value.map((row) => Number(row.cost ?? 0)), color: PALETTE['f56c6c'] },
  {
    name: '收支结余',
    data: trendRows.value.map((row) => Number(row.grossProfit ?? 0)),
    color: PALETTE['67c23a'],
    type: 'bar' as const
  }
])

const loadData = async () => {
  loading.value = true
  try {
    data.value = await getStatsDashboard()
  } finally {
    loading.value = false
  }
}

onMounted(loadData)
</script>

<style lang="scss" scoped>
.dash-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.dash-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;

  &__text {
    font-size: 14px;
    font-weight: 600;
    color: var(--el-text-color-primary, var(--color-palette-303133));
  }

  &__sub {
    margin-left: 8px;
    font-size: 12px;
    font-weight: 400;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}

.kpi-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

@media (width >= 1200px) {
  .kpi-row {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

.kpi {
  padding: 16px 24px;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;

  &__label {
    font-size: 13px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__value {
    margin-top: 8px;
    font-size: 30px;
    font-weight: 700;
    line-height: 1.15;
    color: var(--el-text-color-primary, var(--color-palette-303133));
    font-variant-numeric: tabular-nums;
  }

  &__unit {
    margin-left: 4px;
    font-size: 14px;
    font-weight: 500;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__hint {
    margin-top: 8px;
    font-size: 12px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }

  &--primary &__value {
    color: var(--accent-text);
  }

  &--danger &__value {
    color: var(--color-palette-f56c6c);
  }
}

.two-col {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}

@media (width >= 1200px) {
  .two-col {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }
}

.block-title {
  margin-bottom: 12px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary, var(--color-palette-303133));

  &__hint {
    margin-left: 8px;
    font-size: 12px;
    font-weight: 400;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}

.todo-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.todo-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  background: var(--el-fill-color-lighter, var(--color-palette-fafafa));
  border-radius: 8px;

  &__name {
    font-size: 13px;
    color: var(--el-text-color-regular, var(--color-palette-606266));
  }

  &__value {
    font-size: 18px;
    font-weight: 600;
    color: var(--el-text-color-primary, var(--color-palette-303133));
    font-variant-numeric: tabular-nums;

    &.is-warn {
      color: var(--color-palette-e6a23c);
    }
  }
}

.todo-note {
  margin-top: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
}

.device-box {
  display: flex;
  align-items: center;
  gap: 24px;

  &__pct {
    font-size: 20px;
    font-weight: 700;
    color: var(--el-text-color-primary, var(--color-palette-303133));
  }

  &__sub {
    margin-top: 4px;
    font-size: 12px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__legend {
    display: flex;
    flex-direction: column;
    gap: 8px;
    font-size: 13px;
    color: var(--el-text-color-regular, var(--color-palette-606266));
  }

  &__tip {
    font-size: 12px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}
</style>
