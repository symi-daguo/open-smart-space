<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div v-if="issues.length" class="block">
    <div class="block-title">
      <Icon icon="ep:warning" class="mr-5px" />整改项（{{ issues.length }}）
    </div>
    <el-table :data="issues" size="small" class="saas-table">
      <el-table-column label="整改要求" min-width="220" show-overflow-tooltip prop="description" />
      <el-table-column label="期限" width="110">
        <template #default="{ row }">{{ row.dueDate || '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="96" align="center">
        <template #default="{ row }">
          <el-tag :type="INSPECTION_ISSUE_STATUS[row.status]?.type || 'info'" effect="light" size="small">
            {{ row.statusLabel || INSPECTION_ISSUE_STATUS[row.status]?.label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="复检单号" width="150">
        <template #default="{ row }">{{ row.recheckNo || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="130" align="center">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 1"
            link
            type="primary"
            @click="advance(row.id, 2)"
            v-hasPermi="['saas:project:inspection:rework']"
          >
            标记已整改
          </el-button>
          <el-button
            v-if="row.status === 2"
            link
            type="success"
            @click="advance(row.id, 3)"
            v-hasPermi="['saas:project:inspection:rework']"
          >
            标记已复检
          </el-button>
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { INSPECTION_ISSUE_STATUS, updateInspectionIssue, type InspectionIssueVO } from '@/api/saas/project'

/**
 * 巡检整改项列表
 *
 * 单独成组件：整改项的推进（待整改 → 已整改 → 已复检）是巡检之后独立的工作流，
 * 和「填巡检项」共用同一个弹窗但完全不共享状态，混在一起只会让两边都难改。
 */
defineOptions({ name: 'ProjectInspectionIssueList' })

defineProps<{ issues: InspectionIssueVO[] }>()
const emit = defineEmits(['done'])
const message = useMessage()

const advance = async (issueId: string | number, status: number) => {
  await message.confirm(status === 2 ? '确认该整改项已整改？' : '确认该整改项已复检通过？', '整改项推进')
  await updateInspectionIssue(issueId, status)
  message.success('已更新')
  emit('done')
}
</script>

<style lang="scss" scoped>
.block {
  margin-top: 16px;
}

.block-title {
  display: flex;
  align-items: center;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 12px;
}
</style>
