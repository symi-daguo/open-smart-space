<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="day-panel">
    <div class="day-panel-head">
      <span class="day-title">{{ title }} 的预约</span>
      <el-tag size="small" effect="plain" round>共 {{ list.length }} 条</el-tag>
    </div>

    <div v-loading="loading" class="day-list">
      <div v-for="item in list" :key="item.id" class="day-item">
        <div class="day-item-head">
          <span class="time mono">{{ timeOf(item.appointTime) }}</span>
          <el-tag
            :type="APPOINTMENT_STATUS[item.status]?.type || 'info'"
            effect="light"
            round
            size="small"
          >
            {{ APPOINTMENT_STATUS[item.status]?.label || '未知' }}
          </el-tag>
        </div>

        <div class="day-item-body">
          <div class="cell-main">{{ item.customerName }}</div>
          <div class="cell-sub">
            {{ item.phone || '无电话' }}
            <span v-if="item.remark"> · {{ item.remark }}</span>
          </div>
        </div>

        <div class="day-item-foot">
          <AppointmentStatusActions :row="item" @success="emit('refresh')" />
          <span class="foot-right">
            <el-button
              link
              type="primary"
              @click="emit('edit', item)"
              v-hasPermi="['saas:customer:appointment:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click="emit('delete', item)"
              v-hasPermi="['saas:customer:appointment:delete']"
            >
              删除
            </el-button>
          </span>
        </div>
      </div>

      <el-empty
        v-if="!loading && list.length === 0"
        description="这一天还没有预约"
        :image-size="72"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatDate } from '@/utils/formatTime'
import { APPOINTMENT_STATUS } from '@/api/saas/customer'
import AppointmentStatusActions from './AppointmentStatusActions.vue'

/**
 * 日历右侧「当天预约」面板
 *
 * 从 appointment/index.vue 拆出来：父页面还要放筛选条、日历、列表视图、表单，
 * 再加上这一块连样式会破 400 行。
 */
defineOptions({ name: 'CustomerAppointmentDayPanel' })

defineProps<{
  title: string
  list: any[]
  loading?: boolean
}>()

const emit = defineEmits(['refresh', 'edit', 'delete'])

const timeOf = (time?: string) => (time ? formatDate(time, 'HH:mm') : '—')
</script>

<style lang="scss" scoped>
.day-panel {
  height: 100%;
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 12px;
  display: flex;
  flex-direction: column;
}

.day-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.day-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.day-list {
  flex: 1;
  overflow-y: auto;
  max-height: 520px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.day-item {
  border: 1px solid var(--border-base, var(--color-palette-eef0f5));
  border-radius: 8px;
  padding: 12px 12px;
  background: var(--container-bg, var(--color-palette-ffffff));
}

.day-item-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.time {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.day-item-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}

.foot-right {
  display: inline-flex;
  gap: 4px;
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
</style>
