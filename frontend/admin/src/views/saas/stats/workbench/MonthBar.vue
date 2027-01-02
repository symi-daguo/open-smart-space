<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="month-bar">
    <div class="month-item">
      <span class="month-item__label">本月签约额</span>
      <span class="month-item__value">{{ loaded ? '¥' + money(month.signAmount) : '—' }}</span>
    </div>
    <div class="month-item">
      <span class="month-item__label">本月回款</span>
      <span class="month-item__value">{{ loaded ? '¥' + money(month.receiptAmount) : '—' }}</span>
    </div>
    <div class="month-item">
      <el-tooltip :content="month.targetNote || '算不出来'" placement="top">
        <span class="month-item__label month-item__label--tip">目标完成率</span>
      </el-tooltip>
      <!-- null 显示「—」：没有目标表，拿 0% 骗人比不显示糟得多 -->
      <span class="month-item__value month-item__value--muted">
        {{ month.targetRate == null ? '—' : month.targetRate + '%' }}
      </span>
    </div>
    <div v-if="show?.margin" class="month-item">
      <el-tooltip :content="month.grossMarginNote || '—'" placement="top">
        <span class="month-item__label month-item__label--tip">本月毛利率</span>
      </el-tooltip>
      <!-- null 说明成本没维护，显示「—」而不是 100%：假的满毛利比不显示更有害 -->
      <span class="month-item__value month-item__value--muted">
        {{ month.grossMarginRate == null ? '—' : month.grossMarginRate + '%' }}
      </span>
    </div>
    <div v-if="show?.signed" class="month-item">
      <el-tooltip content="累计值：有过已签约方案的客户去重数，不是本月新增" placement="top">
        <span class="month-item__label month-item__label--tip">累计签约客户</span>
      </el-tooltip>
      <span class="month-item__value">{{ loaded ? (month.signedCustomers ?? 0) : '—' }}</span>
    </div>
    <div v-if="show?.team" class="month-item">
      <span class="month-item__label">团队人员</span>
      <span class="month-item__value">{{ loaded ? (month.teamMembers ?? 0) : '—' }}</span>
    </div>
    <div class="month-note">目标完成率算不出来：系统没有配置销售目标</div>
  </div>
</template>

<script setup lang="ts">
import type { WorkbenchMonth } from '@/api/saas/stats'
import { formatAmount } from '@/utils/format'

defineOptions({ name: 'WorkbenchMonthBar' })

defineProps<{
  month: WorkbenchMonth
  /** 三项新指标的显示开关，由工作台卡片配置控制 */
  show?: { margin?: boolean; signed?: boolean; team?: boolean }
  /** 是否成功加载过一次；没加载过时显示「—」而不是 ¥0.00 */
  loaded?: boolean
}>()

const money = (value?: number) =>
  formatAmount(value)
</script>

<style lang="scss" scoped>
.month-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 24px;
}

.month-item {
  display: flex;
  align-items: baseline;
  gap: 8px;

  &__label {
    font-size: 13px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));

    &--tip {
      cursor: help;
      border-bottom: 1px dashed var(--el-border-color, var(--color-palette-dcdfe6));
    }
  }

  &__value {
    font-size: 18px;
    font-weight: 700;
    color: var(--el-text-color-primary, var(--color-palette-303133));
    font-variant-numeric: tabular-nums;

    &--muted {
      color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
    }
  }
}

.month-note {
  font-size: 11px;
  color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
}
</style>
