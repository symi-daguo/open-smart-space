<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="agent-audit-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="88px">
        <el-form-item label="API Key">
          <el-select
            v-model="queryParams.apiKeyId"
            placeholder="全部 Key"
            clearable
            filterable
            class="!w-240px"
          >
            <el-option
              v-for="k in keyOptions"
              :key="k.id"
              :label="`${k.name || '未命名'}（${k.keyPrefix}）`"
              :value="k.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="工具">
          <el-select v-model="queryParams.toolName" placeholder="全部工具" clearable class="!w-200px">
            <el-option
              v-for="t in toolOptions"
              :key="t.toolName"
              :label="t.label || t.toolName"
              :value="t.toolName"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="调用时间">
          <el-date-picker
            v-model="timeRange"
            type="datetimerange"
            value-format="YYYY-MM-DD HH:mm:ss"
            start-placeholder="开始"
            end-placeholder="结束"
            class="!w-360px"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-alert
        class="tip"
        type="info"
        :closable="false"
        show-icon
        title="日志由未来的网关写入，本轮只读"
        description="这里看不到数据是正常的：还没有对外网关在记录调用。界面先备好，网关接进来就有内容。"
      />

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="调用时间" width="180" align="center">
          <template #default="{ row }">
            <span class="tabular-nums">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm:ss') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="API Key" min-width="180">
          <template #default="{ row }">
            <div class="cell-main">{{ row.keyName || '（Key 已删除）' }}</div>
            <div class="cell-sub">#{{ row.apiKeyId ?? '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="工具" min-width="160">
          <template #default="{ row }">
            <span class="mono">{{ row.toolName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="150" align="center">
          <template #default="{ row }">
            <el-tooltip :content="resultHint(row.resultCode)" placement="top">
              <el-tag :type="row.resultCode === 0 ? 'success' : 'danger'" effect="light" round>
                {{ resultLabel(row.resultCode) }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="操作对象" width="130" align="center">
          <template #default="{ row }">
            <span v-if="row.bizId" class="mono tabular-nums">#{{ row.bizId }}</span>
            <span v-else class="cell-sub">只读查询</span>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="100" align="center">
          <template #default="{ row }">
            <span class="tabular-nums">{{ row.costMs ?? '—' }} ms</span>
          </template>
        </el-table-column>
        <el-table-column label="来源 IP" width="140" align="center">
          <template #default="{ row }">
            <span class="tabular-nums">{{ row.ip || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="入参摘要" min-width="240" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono">{{ row.paramsDigest || '—' }}</span>
          </template>
        </el-table-column>
        <template #empty>
<TableEmptyState>
          <el-empty description="还没有调用记录" />
        </TableEmptyState>
</template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  getAuditPage,
  getKeyPage,
  getToolCatalog,
  type AgentAuditVO,
  type AgentKeyVO,
  type AgentToolCatalogVO
} from '@/api/saas/agent'

defineOptions({ name: 'SaasAgentAudit' })

useTitle('审计日志')

const loading = ref(true)
const list = ref<AgentAuditVO[]>([])
const total = ref(0)
const keyOptions = ref<AgentKeyVO[]>([])
const toolOptions = ref<AgentToolCatalogVO[]>([])
const timeRange = ref<[string, string] | null>(null)

/**
 * resultCode 中文映射 —— 与后端两处常量严格对应：
 *   AgentKeyService.AUDIT_*（1-8，鉴权/策略阶段）
 *   AgentGatewayService.RESULT_*（210-213，工具执行阶段）
 * 加新码时两边一起改，否则管理面只能看到「失败 214」这种没人看得懂的数字。
 */
const RESULT_TEXT: Record<number, [string, string]> = {
  0: ['成功', '调用成功，已进入业务处理'],
  1: ['Key 无效', 'key 格式不对、不存在，或哈希不匹配'],
  2: ['IP 不允许', '调用方 IP 不在该 key 的 IP 白名单内'],
  3: ['触发限流', '该 key 在本分钟内已超过 rateLimit 次'],
  4: ['配额超限', '该 key 当日调用次数已达策略上限'],
  5: ['不在时间窗', '当前时间不在策略允许的调用时段内'],
  6: ['策略停用', '该机器人账号的调用策略被停用'],
  7: ['Key 已停用', '这把 key 在管理面被关闭了'],
  8: ['Key 已过期', '这把 key 已超过 expiresAt'],
  210: ['工具不存在', '请求的工具名不在内置工具清单里'],
  211: ['工具未授权', '该机器人账号没有被授予这个工具'],
  212: ['需人工确认', '工具标记了 needConfirm，网关不直接执行'],
  213: ['执行失败', '工具执行时下游报错（设备不可达、业务校验失败等）'],
  214: ['请求不合法', '请求体不是合法 JSON 或必填字段为空，没进业务代码就失败']
}

const resultLabel = (code?: number) => (RESULT_TEXT[code as number]?.[0] ?? '失败 ' + (code ?? ''))
const resultHint = (code?: number) => (RESULT_TEXT[code as number]?.[1] ?? '未定义的返回码')

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  apiKeyId: undefined as number | undefined,
  toolName: undefined as string | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const params: Record<string, any> = {
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize
    }
    if (queryParams.apiKeyId) params.apiKeyId = queryParams.apiKeyId
    if (queryParams.toolName) params.toolName = queryParams.toolName
    if (timeRange.value?.length === 2) {
      params.startTime = timeRange.value[0]
      params.endTime = timeRange.value[1]
    }
    const data = await getAuditPage(params)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.apiKeyId = undefined
  queryParams.toolName = undefined
  timeRange.value = null
  handleQuery()
}

onMounted(async () => {
  // 下拉只是筛选辅助：任一失败都不该让日志页打不开
  const [keys, catalog] = await Promise.all([
    getKeyPage({ pageNo: 1, pageSize: 100 }).catch(() => ({ list: [] })),
    getToolCatalog().catch(() => [])
  ])
  keyOptions.value = keys?.list || []
  toolOptions.value = catalog || []
  await getList()
})
</script>

<style lang="scss" scoped>
.agent-audit-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.tip {
  border-radius: 8px;
  margin-bottom: 12px;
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

.tabular-nums {
  font-variant-numeric: tabular-nums;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
}
</style>
