<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    :model-value="visible"
    title="工具授权总览"
    width="1020px"
    destroy-on-close
    @update:model-value="emit('update:visible', $event)"
  >
    <div v-loading="loading" class="access-body">
      <el-alert type="info" :closable="false" show-icon class="tip">
        <p>
          <b>站内助手</b>（大模型配置里的「可操作板块」白名单，为空时只放行低风险只读工具）与
          <b>API Key / MCP</b>（下表「工具与策略」里逐个勾选的授权）是两套独立配置；
          <b>板块关闭</b>时两边都不会暴露该工具。
        </p>
        <p>此表只读，用于核对「某个工具到底谁能用」；要改授权请分别到「大模型配置」和每把 Key 的「工具与策略」里改。</p>
      </el-alert>

      <div v-if="overview" class="summary-row">
        <el-tag type="info" effect="plain">工具 {{ overview.tools.length }} 个</el-tag>
        <el-tag type="info" effect="plain">
          API Key {{ overview.enabledKeyCount }} / {{ overview.keyCount }} 把启用中
        </el-tag>
        <el-tag type="info" effect="plain">站内助手模型配置 {{ overview.enabledLlmCount }} 个启用中</el-tag>
        <el-tag v-if="disabledModuleToolCount > 0" type="danger" effect="plain">
          {{ disabledModuleToolCount }} 个工具所属板块已关闭
        </el-tag>
      </div>

      <el-table v-loading="loading" :data="overview?.tools || []" border stripe size="small" max-height="540">
        <el-table-column label="工具" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.label }}</div>
            <div class="cell-sub mono">{{ row.toolName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="板块" min-width="120">
          <template #default="{ row }">
            <span>{{ row.moduleName || '—' }}</span>
            <el-tag v-if="row.moduleEnabled === false" type="danger" size="small" effect="plain" class="ml-4px">
              已关闭
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="风险" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="riskType(row.riskLevel)" size="small" effect="light">
              {{ riskLabel(row.riskLevel) }}
            </el-tag>
            <div v-if="row.needConfirm" class="cell-sub">需确认</div>
          </template>
        </el-table-column>
        <el-table-column label="站内助手" min-width="200">
          <template #default="{ row }">
            <template v-if="row.chatExposed">
              <el-tag type="success" size="small" effect="plain">放行</el-tag>
              <span class="sub-text">（{{ row.chatConfigNames.join('、') }}）</span>
            </template>
            <el-tag v-else type="info" size="small" effect="plain">未放行</el-tag>
            <div v-if="row.chatDefault" class="cell-sub">最小集默认工具（白名单为空时放行）</div>
          </template>
        </el-table-column>
        <el-table-column label="API Key / MCP" min-width="170">
          <template #default="{ row }">
            <template v-if="row.keyGrantCount > 0">
              <el-tag type="success" size="small" effect="plain">{{ row.keyGrantCount }} 把 Key</el-tag>
              <div class="cell-sub">{{ row.keyNames.join('、') }}</div>
            </template>
            <el-tag v-else type="info" size="small" effect="plain">未授权</el-tag>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getToolAccessOverview, RISK_LEVEL, type AgentAccessOverviewVO } from '@/api/saas/agent'

defineOptions({ name: 'AgentAccessOverviewDialog' })

const props = defineProps<{ visible: boolean }>()
const emit = defineEmits<{ (e: 'update:visible', value: boolean): void }>()

const loading = ref(false)
const overview = ref<AgentAccessOverviewVO>()

const disabledModuleToolCount = computed(
  () => (overview.value?.tools || []).filter((t) => t.moduleEnabled === false).length
)

const riskLabel = (level?: string) => RISK_LEVEL[level || '']?.label || level || '—'
const riskType = (level?: string) => RISK_LEVEL[level || '']?.type || 'info'

watch(
  () => props.visible,
  async (visible) => {
    if (!visible) return
    loading.value = true
    try {
      overview.value = await getToolAccessOverview()
    } catch (e) {
      ElMessage.error(`读取工具授权总览失败：${(e as Error).message || '请稍后重试'}`)
    } finally {
      loading.value = false
    }
  },
  { immediate: true }
)
</script>

<style lang="scss" scoped>
.access-body {
  min-height: 240px;
}

.tip {
  margin-bottom: 10px;
}

.tip p {
  margin: 0 0 4px;
  line-height: 1.6;
}

.tip p:last-child {
  margin-bottom: 0;
}

.summary-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.cell-main {
  font-weight: 500;
}

.cell-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.5;
}

.mono {
  font-family: var(--el-font-family-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
}

.sub-text {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ml-4px {
  margin-left: 4px;
}
</style>