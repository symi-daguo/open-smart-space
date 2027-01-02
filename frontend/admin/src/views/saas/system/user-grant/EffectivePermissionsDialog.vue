<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <Dialog v-model="dialogVisible" title="最终生效权限" width="860px">
    <div v-loading="loading">
      <el-alert
        v-if="data?.superAdmin"
        type="warning"
        :closable="false"
        show-icon
        title="该员工是超级管理员：拥有全部权限，显式拒绝对他不生效"
        class="mb-12px"
      />
      <div class="summary">
        <span class="summary-item">
          最终生效
          <b>{{ data?.effective?.length || 0 }}</b>
          条
        </span>
        <span class="summary-item">来自角色 {{ data?.fromRole?.length || 0 }} 条</span>
        <span class="summary-item">额外授予 {{ data?.granted?.length || 0 }} 条</span>
        <span class="summary-item">显式拒绝 {{ data?.denied?.length || 0 }} 条</span>
        <span v-if="data?.removedByDeny?.length" class="summary-item warn">
          被拒绝覆盖 {{ data.removedByDeny.length }} 条
        </span>
      </div>

      <el-alert
        v-if="data?.removedByDeny?.length"
        type="info"
        :closable="false"
        show-icon
        class="mb-12px"
        :title="`以下权限角色给了，但被显式拒绝覆盖：${data.removedByDeny.join('、')}`"
      />

      <el-input
        v-model="keyword"
        placeholder="按权限串过滤"
        clearable
        class="mb-8px !w-260px"
      />
      <div class="perm-list">
        <el-tag
          v-for="perm in filteredEffective"
          :key="perm"
          class="perm-tag"
          type="success"
          effect="plain"
        >
          {{ perm }}
        </el-tag>
        <el-empty v-if="filteredEffective.length === 0" description="没有生效的权限" :image-size="60" />
      </div>
    </div>
    <template #footer>
      <el-button @click="dialogVisible = false">关 闭</el-button>
    </template>
  </Dialog>
</template>
<script lang="ts" setup>
import type { EffectivePermissionVO } from '@/api/saas/system/user-grant'

defineOptions({ name: 'SaasUserGrantEffectiveDialog' })

const props = defineProps<{
  data?: EffectivePermissionVO
  loading?: boolean
}>()

const dialogVisible = ref(false)
const keyword = ref('')

const filteredEffective = computed(() => {
  const list = props.data?.effective || []
  const kw = keyword.value.trim()
  return kw ? list.filter((item) => item.includes(kw)) : list
})

const open = () => {
  keyword.value = ''
  dialogVisible.value = true
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.summary {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.summary-item {
  b {
    margin: 0 4px;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  &.warn {
    color: var(--el-color-warning, var(--color-palette-e6a23c));
  }
}

.perm-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  max-height: 380px;
  overflow-y: auto;
}

.perm-tag {
  font-family: var(--el-font-family-mono, monospace);
}
</style>
