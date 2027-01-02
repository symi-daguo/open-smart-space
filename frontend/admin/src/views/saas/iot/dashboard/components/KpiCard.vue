<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="kpi-card" :class="`kpi-card--${tone}`">
    <div class="kpi-card__head">
      <span class="kpi-card__label">{{ label }}</span>
      <Icon v-if="icon" :icon="icon" class="kpi-card__icon" />
    </div>
    <div class="kpi-card__value">
      {{ value }}
      <span v-if="suffix" class="kpi-card__suffix">{{ suffix }}</span>
    </div>
    <div v-if="hint" class="kpi-card__hint">{{ hint }}</div>
  </div>
</template>

<script setup lang="ts">
/**
 * 看板 KPI 卡片
 *
 * 刻意做成「只会显示」的笨组件：格式化（百分比保留几位、总量怎么拼）都留在页面里，
 * 因为同一个数字在不同卡片上的口径不一样（实例卡显示「2/3」，设备卡显示「87」），
 * 组件里再猜一层格式规则，改文案时就得两头找。
 *
 * tone 只影响数字颜色，不改背景：这是浅色后台，一整块橙色底会把页面搞得很吵。
 */
defineOptions({ name: 'DashboardKpiCard' })

withDefaults(
  defineProps<{
    label: string
    /** 已格式化好的值，直接渲染 */
    value: string | number
    /** 单位 / 分母，小字跟在数字后面，如 % 或 / 3 */
    suffix?: string
    /** 副标题：说明这个数怎么算的 */
    hint?: string
    /** default 常规；warn 偏低（橙）；danger 很低（红） */
    tone?: 'default' | 'warn' | 'danger'
    /** Element Plus 图标名，如 ep:monitor */
    icon?: string
  }>(),
  {
    suffix: '',
    hint: '',
    tone: 'default',
    icon: ''
  }
)
</script>

<style lang="scss" scoped>
.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  height: 100%;
  padding: 16px 16px;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  transition: border-color 0.2s;

  &:hover {
    border-color: var(--el-border-color, var(--color-palette-dcdfe6));
  }

  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
  }

  &__label {
    font-size: 13px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__icon {
    font-size: 15px;
    color: var(--el-text-color-placeholder, var(--color-palette-c0c4cc));
  }

  &__value {
    font-size: 28px;
    font-weight: 700;
    line-height: 1.15;
    color: var(--el-text-color-primary, var(--color-palette-303133));
    font-variant-numeric: tabular-nums;
  }

  &__suffix {
    margin-left: 4px;
    font-size: 14px;
    font-weight: 500;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__hint {
    font-size: 12px;
    line-height: 1.5;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }

  /* 门店设备断电是常态，橙色只表示「该看一眼」，不是告警 */
  &--warn &__value {
    color: var(--color-palette-e6a23c);
  }

  &--danger &__value {
    color: var(--color-palette-f56c6c);
  }
}
</style>
