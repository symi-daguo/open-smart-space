<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="doc-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" ref="queryFormRef" :inline="true" label-width="82px">
        <el-form-item label="巡检单号" prop="inspectionNo">
          <el-input
            v-model="queryParams.inspectionNo"
            placeholder="XJyyyyMMdd"
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目" prop="projectId">
          <el-select v-model="queryParams.projectId" placeholder="全部项目" clearable filterable class="!w-200px">
            <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型" prop="type">
          <el-select v-model="queryParams.type" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(label, key) in INSPECTION_TYPE" :key="key" :label="label" :value="Number(key)" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in INSPECTION_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:project:inspection:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建巡检单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 张巡检单
          <span class="sub-hint">巡检项不合格会自动生成整改项，全部整改完巡检单才转「整改完成」</span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="巡检单" min-width="180">
          <template #default="{ row }">
            <div class="cell-main">{{ row.inspectionNo }}</div>
            <div class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="项目" min-width="180">
          <template #default="{ row }">{{ row.projectName || '项目 #' + row.projectId }}</template>
        </el-table-column>
        <el-table-column label="类型" width="100">
          <template #default="{ row }">
            <span>{{ row.typeLabel || INSPECTION_TYPE[row.type] || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="巡检人" width="110">
          <template #default="{ row }">{{ row.inspectorName || '—' }}</template>
        </el-table-column>
        <el-table-column label="巡检时间" width="150">
          <template #default="{ row }">
            <span>{{ row.inspectTime ? formatDate(row.inspectTime, 'YYYY-MM-DD HH:mm') : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="不合格项" width="96" align="center">
          <template #default="{ row }">
            <span :class="row.issueCount ? 'danger' : 'cell-sub'">{{ row.issueCount || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="106" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || INSPECTION_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm('view', row.id)">详情</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm('edit', row.id)"
              v-hasPermi="['saas:project:inspection:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status <= 2"
              link
              type="danger"
              @click="handleCancel(row)"
              v-hasPermi="['saas:project:inspection:cancel']"
            >
              作废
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

    <InspectionForm ref="formRef" :project-list="projectList" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  INSPECTION_STATUS,
  INSPECTION_TYPE,
  getInspectionPage,
  cancelInspection,
  getProjectPage,
  type InspectionVO
} from '@/api/saas/project'
import InspectionForm from './InspectionForm.vue'

defineOptions({ name: 'SaasProjectInspection' })

useTitle('项目巡检单')

const message = useMessage()
const route = useRoute()

const loading = ref(true)
const list = ref<InspectionVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const formRef = ref()
const projectList = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  inspectionNo: undefined as string | undefined,
  projectId: undefined as string | undefined,
  type: undefined as number | undefined,
  status: undefined as number | undefined
})

const statusTag = (status: number) => INSPECTION_STATUS[status]?.type || 'info'

const getList = async () => {
  loading.value = true
  try {
    const data = await getInspectionPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.inspectionNo = undefined
  queryParams.projectId = undefined
  queryParams.type = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (mode: 'create' | 'edit' | 'view', id?: number) => {
  formRef.value?.open(mode, id)
}

const handleCancel = async (row: InspectionVO) => {
  await message.delConfirm(`作废巡检单「${row.inspectionNo}」？已有整改项的巡检单不能作废。`)
  await cancelInspection(row.id, '手工作废')
  message.success('已作废')
  await getList()
}

onMounted(async () => {
  // 从项目列表「单据 → 巡检单」跳过来时带 projectId，直接按项目过滤
  // 雪花 id 是 19 位，超过 JS 安全整数，必须原样透传字符串，不能 Number()
  const pid = route.query.projectId == null ? undefined : String(route.query.projectId)
  if (pid) queryParams.projectId = pid
  await getList()
  const page = await getProjectPage({ pageNo: 1, pageSize: 100 })
  projectList.value = page?.list || []
})
</script>

<style lang="scss" scoped>
.doc-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.left-hint {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.sub-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary);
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

.danger {
  color: var(--danger-text);
  font-variant-numeric: tabular-nums;
}
</style>
