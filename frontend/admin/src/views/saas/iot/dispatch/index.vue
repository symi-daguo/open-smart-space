<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="dispatch-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="场景编号">
          <el-input
            v-model="queryParams.sceneId"
            placeholder="场景 id"
            clearable
            class="!w-120px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="HA 实例">
          <el-select v-model="queryParams.instanceId" placeholder="全部" clearable class="!w-170px">
            <el-option v-for="ins in instanceOptions" :key="ins.id" :label="ins.name" :value="ins.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in DISPATCH_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="下发时间">
          <el-date-picker
            v-model="createTimeRange"
            type="datetimerange"
            value-format="YYYY-MM-DD HH:mm:ss"
            range-separator="至"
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
        class="mb-12px"
        type="info"
        :closable="false"
        show-icon
        title="下发记录是审计凭据：不可修改、不可删除。重试不会覆盖原记录，而是新建一条并在备注里标注来源。"
      />

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="编号" prop="id" width="180" show-overflow-tooltip />
        <el-table-column label="场景 / 项目" min-width="150">
          <template #default="{ row }">
            <div class="cell-main">场景 #{{ row.sceneId }}</div>
            <div v-if="row.projectId" class="cell-sub">项目 #{{ row.projectId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="DISPATCH_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ DISPATCH_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="成功 / 失败 / 总数" width="150" align="center" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="ok">{{ row.successActions ?? 0 }}</span>
            <span class="sep">/</span>
            <span class="bad">{{ row.failedActions ?? 0 }}</span>
            <span class="sep">/</span>
            <span>{{ row.totalActions ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="错误摘要" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.errorMsg" class="err-text">{{ row.errorMsg }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作人" width="110" show-overflow-tooltip>
          <template #default="{ row }">{{ row.operator || '—' }}</template>
        </el-table-column>
        <el-table-column label="下发时间" width="150" class-name="tabular-nums">
          <template #default="{ row }">
            {{ formatDate(row.dispatchedAt || row.createTime, 'YYYY-MM-DD HH:mm') }}
          </template>
        </el-table-column>
        <el-table-column label="备注" width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.remark" class="muted">{{ row.remark }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)" v-hasPermi="['saas:iot:dispatch:get']">
              详情
            </el-button>
            <el-button
              v-if="row.status === 3 || row.status === 4"
              link
              type="warning"
              @click="handleRetry(row)"
              v-hasPermi="['saas:iot:dispatch:retry']"
            >
              重试
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- 详情 -->
    <el-dialog v-model="detailVisible" title="下发详情" width="820px" append-to-body>
      <div v-loading="detailLoading" class="detail-body">
        <div class="detail-head">
          <el-tag :type="DISPATCH_STATUS[detail.status]?.type || 'info'" effect="dark">
            {{ DISPATCH_STATUS[detail.status]?.label || '未知' }}
          </el-tag>
          <span class="head-text">
            成功 {{ detail.successActions ?? 0 }} · 失败 {{ detail.failedActions ?? 0 }} · 共
            {{ detail.totalActions ?? 0 }} 条
          </span>
          <span class="head-text muted">
            {{ formatDate(detail.dispatchedAt, 'YYYY-MM-DD HH:mm:ss') }}
            <template v-if="detail.finishedAt">
              → {{ formatDate(detail.finishedAt, 'YYYY-MM-DD HH:mm:ss') }}
            </template>
          </span>
        </div>

        <div v-if="detail.errorMsg" class="err-box">{{ detail.errorMsg }}</div>

        <div class="section-title">逐条结果</div>
        <el-table :data="resultItems" size="small" max-height="240">
          <el-table-column label="实体" prop="entityId" min-width="190" show-overflow-tooltip />
          <el-table-column label="调用" width="170">
            <template #default="{ row }">{{ row.domain }}.{{ row.service }}</template>
          </el-table-column>
          <el-table-column label="结果" width="80" align="center">
            <template #default="{ row }">
              <el-tag :type="row.success ? 'success' : 'danger'" size="small" effect="light">
                {{ row.success ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="耗时" width="80" align="center">
            <template #default="{ row }">{{ row.costMs ?? 0 }}ms</template>
          </el-table-column>
          <el-table-column label="错误" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="err-text">{{ row.error || '—' }}</span>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>

        <div class="section-title">实际下发的动作（payload 快照）</div>
        <pre class="json-view">{{ prettyPayload }}</pre>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { DISPATCH_STATUS, getDispatchPage, getDispatch, retryDispatch } from '@/api/saas/iot/scene'
import { getInstanceSimpleList } from '@/api/saas/iot/instance'

defineOptions({ name: 'SaasIotDispatch' })

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const instanceOptions = ref<any[]>([])
const createTimeRange = ref<string[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  sceneId: undefined as any,
  instanceId: undefined as number | undefined,
  status: undefined as number | undefined,
  createTimeBegin: undefined as string | undefined,
  createTimeEnd: undefined as string | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const d = await getDispatchPage(queryParams)
    list.value = d.list
    total.value = d.total
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  queryParams.createTimeBegin = createTimeRange.value?.[0]
  queryParams.createTimeEnd = createTimeRange.value?.[1]
  getList()
}

const resetQuery = () => {
  queryParams.sceneId = undefined
  queryParams.instanceId = undefined
  queryParams.status = undefined
  queryParams.createTimeBegin = undefined
  queryParams.createTimeEnd = undefined
  createTimeRange.value = []
  handleQuery()
}

const loadInstances = async () => {
  try {
    instanceOptions.value = (await getInstanceSimpleList()) || []
  } catch (e) {
    // 实例下拉只是筛选辅助，加载失败不该挡住记录查看
    instanceOptions.value = []
  }
}

// ============ 详情 ============

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<any>({})

const resultItems = computed(() => {
  if (!detail.value.result) return []
  try {
    const parsed = JSON.parse(detail.value.result)
    return Array.isArray(parsed) ? parsed : []
  } catch (e) {
    return []
  }
})

const prettyPayload = computed(() => {
  if (!detail.value.payload) return ''
  try {
    return JSON.stringify(JSON.parse(detail.value.payload), null, 2)
  } catch (e) {
    return detail.value.payload
  }
})

const openDetail = async (id: number) => {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = {}
  try {
    detail.value = (await getDispatch(id)) || {}
  } finally {
    detailLoading.value = false
  }
}

// ============ 重试 ============

const handleRetry = async (row: any) => {
  await message.confirm(
    `将按原样重新下发这 ${row.totalActions ?? 0} 条动作到同一实例。\n` +
      '重试会新建一条记录，原记录的失败结果会保留，确定继续吗？'
  )
  const newId = await retryDispatch(row.id)
  message.success('已重新下发，可在新的记录里查看结果')
  await getList()
  await openDetail(newId)
}

onMounted(async () => {
  await Promise.all([getList(), loadInstances()])
})
</script>

<style lang="scss" scoped>
.dispatch-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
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

.ok {
  color: var(--color-palette-16a34a);
  font-weight: 600;
}

.bad {
  color: var(--danger-text);
  font-weight: 600;
}

.sep {
  margin: 0 4px;
  color: var(--color-palette-c8c8d4);
}

.muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.err-text {
  font-size: 12px;
  color: var(--danger-text);
}

.detail-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.detail-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;

  .head-text {
    font-size: 13px;
    color: var(--text-primary, var(--color-palette-17407f));
  }
}

.err-box {
  font-size: 12px;
  line-height: 1.7;
  color: var(--danger-text);
  background: var(--state-danger-bg);
  border: 1px solid var(--color-palette-fecaca);
  border-radius: 8px;
  padding: 8px 12px;
}

.section-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.json-view {
  max-height: 260px;
  overflow: auto;
  background: var(--color-palette-0f172a);
  color: var(--color-palette-e2e8f0);
  border-radius: 8px;
  padding: 12px 16px;
  font-size: 12px;
  line-height: 1.6;
  margin: 0;
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
