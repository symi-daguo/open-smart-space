<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="doc-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" ref="queryFormRef" :inline="true" label-width="82px">
        <el-form-item label="验收单号" prop="acceptanceNo">
          <el-input
            v-model="queryParams.acceptanceNo"
            placeholder="YSyyyyMMdd"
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
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in ACCEPTANCE_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:project:acceptance:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建验收单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 张验收单
          <span class="sub-hint">同一项目同一阶段只能有一张有效单；确认通过后自动回写项目状态</span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="验收单" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.acceptanceNo }}</div>
            <div class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="项目 / 阶段" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.projectName || '项目 #' + row.projectId }}</div>
            <div class="cell-sub">{{ row.stageName || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="客户签字人" width="150">
          <template #default="{ row }">
            <div class="cell-main">{{ row.signerName || '—' }}</div>
            <div class="cell-sub">{{ row.signerPhone || '未留电话' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || ACCEPTANCE_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="验收时间" width="150">
          <template #default="{ row }">
            <span>{{ row.acceptTime ? formatDate(row.acceptTime, 'YYYY-MM-DD HH:mm') : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="确认人" width="110">
          <template #default="{ row }">{{ row.confirmUserName || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm('view', row.id)">详情</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm('edit', row.id)"
              v-hasPermi="['saas:project:acceptance:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status <= 2"
              link
              type="danger"
              @click="handleCancel(row)"
              v-hasPermi="['saas:project:acceptance:cancel']"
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

    <AcceptanceForm ref="formRef" :project-list="projectList" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  ACCEPTANCE_STATUS,
  getAcceptancePage,
  cancelAcceptance,
  getProjectPage,
  type AcceptanceVO
} from '@/api/saas/project'
import AcceptanceForm from './AcceptanceForm.vue'

defineOptions({ name: 'SaasProjectAcceptance' })

useTitle('项目验收单')

const message = useMessage()
const route = useRoute()

const loading = ref(true)
const list = ref<AcceptanceVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const formRef = ref()
const projectList = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  acceptanceNo: undefined as string | undefined,
  projectId: undefined as string | undefined,
  status: undefined as number | undefined
})

const statusTag = (status: number) => ACCEPTANCE_STATUS[status]?.type || 'info'

const getList = async () => {
  loading.value = true
  try {
    const data = await getAcceptancePage(queryParams)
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
  queryParams.acceptanceNo = undefined
  queryParams.projectId = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (mode: 'create' | 'edit' | 'view', id?: number) => {
  formRef.value?.open(mode, id)
}

const handleCancel = async (row: AcceptanceVO) => {
  await message.delConfirm(`作废验收单「${row.acceptanceNo}」？作废后该阶段可以重新开一张验收单，原单保留可查。`)
  await cancelAcceptance(row.id, '手工作废')
  message.success('已作废')
  await getList()
}

onMounted(async () => {
  // 从项目列表「单据 → 验收单」跳过来时带 projectId，直接按项目过滤
  // 雪花 id 是 19 位，超过 JS 安全整数，必须原样透传字符串，不能 Number()
  const pid = route.query.projectId == null ? undefined : String(route.query.projectId)
  if (pid) queryParams.projectId = pid
  await getList()
  // 项目下拉一次性拉取（门店级数据量，100 条够用；搜索框仍可 filterable 本地过滤）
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
</style>
