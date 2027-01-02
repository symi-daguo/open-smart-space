<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-calendar :model-value="modelValue" @update:model-value="onUpdate">
    <template #date-cell="{ data }">
      <div class="day-cell" :class="{ 'has-item': countOf(data.day) > 0 }">
        <span class="day-num">{{ dayNumber(data.day) }}</span>
        <span v-if="countOf(data.day) > 0" class="day-badge">{{ countOf(data.day) }}</span>
      </div>
    </template>
  </el-calendar>
</template>

<script setup lang="ts">
/**
 * 预约日历
 *
 * 只负责「画格子 + 在格子上标当天预约数」，数据由父页面按月拉好传进来（counts）。
 * 拆成组件的原因：父页面还要放当天列表、表单、状态按钮，
 * 日历塞进去会直接破 400 行。
 *
 * 为什么不在这里自己请求：el-calendar 没有「切月」事件，
 * 只能靠 modelValue 的变化推断月份。让父页面统一持有 selectedDate，
 * 「月份变了要重新拉」的判断只存在一处，不会两边各判一次还判得不一样。
 */
defineOptions({ name: 'CustomerAppointmentCalendar' })

const props = defineProps<{
  /** 当前选中的日期 */
  modelValue: Date
  /** 'YYYY-MM-DD' -> 当天预约条数 */
  counts: Record<string, number>
}>()

const emit = defineEmits(['update:modelValue'])

const onUpdate = (value: Date | string) => {
  // el-calendar 正常给 Date，个别版本会回传字符串，统一转成 Date 再往上抛
  emit('update:modelValue', value instanceof Date ? value : new Date(value))
}

/** 'yyyy-MM-dd' -> 2（去掉前导 0，格子小，两位数字挤） */
const dayNumber = (day: string) => String(Number(day.split('-')[2]))

const countOf = (day: string) => props.counts[day] || 0
</script>

<style lang="scss" scoped>
.day-cell {
  position: relative;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;

  &.has-item .day-num {
    font-weight: 600;
    color: var(--accent-text);
  }
}

.day-num {
  font-size: 14px;
  line-height: 1;
}

.day-badge {
  min-width: 16px;
  padding: 0 4px;
  height: 16px;
  line-height: 16px;
  text-align: center;
  font-size: 11px;
  color: var(--color-palette-ffffff);
  background: var(--brand-primary, var(--color-palette-2157ac));
  border-radius: 8px;
}

:deep(.el-calendar-table .el-calendar-day) {
  height: 56px;
  padding: 4px;
}
</style>
