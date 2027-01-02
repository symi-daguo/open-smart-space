<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    :model-value="visible"
    title="丢单原因分析"
    width="480px"
    append-to-body
    @update:model-value="emit('update:visible', $event)"
  >
    <div v-loading="loading" class="stat-body">
      <template v-if="rows.length > 0">
        <div class="stat-total">
          共流失客户 <span class="total-num">{{ total }}</span> 个
        </div>
        <div v-for="row in rows" :key="row.reason" class="stat-row">
          <div class="stat-head">
            <span class="stat-label">{{ reasonLabel(row.reason) }}</span>
            <span class="stat-count">{{ row.count }} 个 · {{ percent(row.count) }}%</span>
          </div>
          <div class="stat-bar">
            <div class="stat-bar-inner" :style="{ width: percent(row.count) + '%' }" />
          </div>
        </div>
      </template>
      <el-empty v-else description="暂无流失客户数据" :image-size="60" />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { getLostReasonStat, lostReasonLabel, type LostReasonStatVO } from '@/api/saas/customer'

defineOptions({ name: 'LostReasonStatDialog' })

const props = defineProps<{ visible: boolean }>()
const emit = defineEmits<{ 'update:visible': [visible: boolean] }>()

const loading = ref(false)
const rows = ref<LostReasonStatVO[]>([])
const total = ref(0)

const reasonLabel = (code: string) => lostReasonLabel(code)

const percent = (count: number) => {
  if (!total.value) return 0
  return Math.round((count / total.value) * 100)
}

const load = async () => {
  loading.value = true
  try {
    const list = (await getLostReasonStat()) || []
    rows.value = list
    total.value = list.reduce((sum, item) => sum + Number(item.count || 0), 0)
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
.stat-body {
  min-height: 120px;
}

.stat-total {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-bottom: 16px;
}

.total-num {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.stat-row {
  margin-bottom: 14px;
}

.stat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 6px;
}

.stat-label {
  color: var(--text-primary, var(--color-palette-17407f));
}

.stat-count {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-variant-numeric: tabular-nums;
}

.stat-bar {
  height: 8px;
  border-radius: 4px;
  background: var(--surface-subtle, var(--color-palette-f2f3f8));
  overflow: hidden;
}

.stat-bar-inner {
  height: 100%;
  border-radius: 4px;
  background: linear-gradient(90deg, var(--color-palette-2157ac), var(--color-palette-2e6bd6));
}
</style>
