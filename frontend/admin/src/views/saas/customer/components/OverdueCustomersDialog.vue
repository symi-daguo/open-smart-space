<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    :model-value="visible"
    title="超期未跟进客户"
    width="480px"
    append-to-body
    @update:model-value="emit('update:visible', $event)"
  >
    <div v-loading="loading" class="overdue-body">
      <template v-if="list.length > 0">
        <div class="overdue-tip">
          以下客户的下次跟进时间已过，共 {{ list.length }} 条（按下次跟进时间先后排列）
        </div>
        <div v-for="row in list" :key="row.id" class="overdue-item">
          <div class="overdue-main">
            <span class="overdue-name">{{ row.name }}</span>
            <span v-if="row.ownerName" class="overdue-owner">归属：{{ row.ownerName }}</span>
          </div>
          <div class="overdue-time">
            下次跟进：
            <span class="text-danger">{{ formatDate(row.nextFollowTime, 'YYYY-MM-DD HH:mm') }}</span>
          </div>
        </div>
      </template>
      <el-empty v-else description="暂无超期未跟进客户" :image-size="60" />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { getOverdueCustomers, type CustomerVO } from '@/api/saas/customer'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'OverdueCustomersDialog' })

const props = defineProps<{ visible: boolean }>()
const emit = defineEmits<{ 'update:visible': [visible: boolean] }>()

const loading = ref(false)
const list = ref<CustomerVO[]>([])

const load = async () => {
  loading.value = true
  try {
    list.value = (await getOverdueCustomers(5)) || []
  } finally {
    loading.value = false
  }
}

watch(
  () => props.visible,
  (open) => {
    if (open) load()
  }
)
</script>

<style lang="scss" scoped>
.overdue-body {
  min-height: 120px;
}

.overdue-tip {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-bottom: 12px;
}

.overdue-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 0;
  border-bottom: 1px solid var(--border-subtle, var(--color-palette-f0f0f5));
}

.overdue-main {
  display: flex;
  align-items: center;
  gap: 12px;
}

.overdue-name {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.overdue-owner {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.overdue-time {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
