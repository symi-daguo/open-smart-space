<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="status-actions">
    <el-button
      v-if="canConfirm"
      link
      type="primary"
      @click="change(2)"
      v-hasPermi="['saas:customer:appointment:update']"
    >
      确认
    </el-button>
    <el-button
      v-if="canArrive"
      link
      type="success"
      @click="change(3)"
      v-hasPermi="['saas:customer:appointment:update']"
    >
      到店
    </el-button>
    <el-button
      v-if="canCancel"
      link
      type="warning"
      @click="change(4)"
      v-hasPermi="['saas:customer:appointment:update']"
    >
      取消
    </el-button>
    <el-button
      v-if="canNoShow"
      link
      type="danger"
      @click="change(5)"
      v-hasPermi="['saas:customer:appointment:update']"
    >
      爽约
    </el-button>
    <span v-if="!hasAnyAction" class="closed-txt">已结束</span>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { APPOINTMENT_STATUS, updateAppointmentStatus } from '@/api/saas/customer'

/**
 * 预约状态流转按钮
 *
 * 允许的流转与后端 CustomerAppointmentServiceImpl.ALLOWED_TRANSITIONS 逐字一致：
 *   1 待确认 → 2 已确认 / 4 已取消
 *   2 已确认 → 3 已到店 / 4 已取消 / 5 爽约
 *   3/4/5 终态，不显示任何按钮
 * 前端只负责「显示哪些按钮」，能不能真的改由后端条件更新判定 ——
 * 前端把按钮画出来不等于允许写，最终以 UPDATE ... WHERE status = 旧值 的结果为准。
 *
 * 把 expectStatus（row.status，也就是用户当前看到的状态）一起提交，
 * 是为了让并发场景下后点的那个人收到「已被他人变更」而不是静默覆盖。
 */
defineOptions({ name: 'CustomerAppointmentStatusActions' })

const props = defineProps<{ row: any }>()
const emit = defineEmits(['success'])

const message = useMessage()

const status = computed(() => Number(props.row?.status))

const canConfirm = computed(() => status.value === 1)
const canArrive = computed(() => status.value === 2)
const canCancel = computed(() => status.value === 1 || status.value === 2)
const canNoShow = computed(() => status.value === 2)
const hasAnyAction = computed(
  () => canConfirm.value || canArrive.value || canCancel.value || canNoShow.value
)

const change = async (target: number) => {
  const label = (APPOINTMENT_STATUS as Record<number, { label: string }>)[target]?.label || '更新'
  await message.confirm(`确定把「${props.row.customerName}」的预约标记为「${label}」吗？`)
  await updateAppointmentStatus({
    id: props.row.id,
    status: target,
    // 我看到的当前状态：后端拿它做条件更新的 WHERE，防止覆盖别人刚写的结果
    expectStatus: status.value
  })
  message.success('状态已更新')
  emit('success')
}
</script>

<style lang="scss" scoped>
.status-actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.closed-txt {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
