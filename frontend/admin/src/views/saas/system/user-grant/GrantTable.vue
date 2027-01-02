<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-table :data="rows" size="small" max-height="420" v-loading="loading">
    <el-table-column label="权限名称" prop="menuName" min-width="140" show-overflow-tooltip />
    <el-table-column label="权限串" prop="permission" min-width="200" show-overflow-tooltip />
    <el-table-column label="到期时间" width="180">
      <template #default="{ row }">
        <span v-if="!row.expireTime">永久有效</span>
        <span v-else :class="{ expired: row.expired }">
          {{ row.expireTime }}
          <el-tag v-if="row.expired" size="small" type="info" class="ml-4px">已过期</el-tag>
        </span>
      </template>
    </el-table-column>
    <el-table-column label="原因" prop="reason" min-width="180" show-overflow-tooltip />
    <el-table-column label="授权时间" width="180">
      <template #default="{ row }">
        <span v-if="row.createTime">{{ formatTime(row.createTime) }}</span>
        <span v-else>-</span>
      </template>
    </el-table-column>
    <el-table-column label="操作" width="90" align="center">
      <template #default="{ row }">
        <el-button
          type="danger"
          link
          v-hasPermi="['saas:system:user-grant:revoke']"
          @click="emit('revoke', row)"
        >
          <Icon icon="ep:delete" />撤销
        </el-button>
      </template>
    </el-table-column>
    <template #empty>
<TableEmptyState>
      <el-empty description="还没有配置" :image-size="60" />
    </TableEmptyState>
</template>
  </el-table>
</template>
<script lang="ts" setup>
import type { UserGrantVO } from '@/api/saas/system/user-grant'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SaasUserGrantTable' })

defineProps<{
  rows: UserGrantVO[]
  loading?: boolean
}>()

const emit = defineEmits(['revoke'])

/** 后端返回的是 'YYYY-MM-DD HH:mm:ss'，这里只做空值兜底，不重复解析 */
const formatTime = (value: string) => formatDate(value, 'YYYY-MM-DD HH:mm')
</script>

<style lang="scss" scoped>
.expired {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  text-decoration: line-through;
}
</style>
