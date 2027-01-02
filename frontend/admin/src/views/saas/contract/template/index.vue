<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="template-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="模板名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="合同模板名称"
            clearable
            class="!w-220px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" />搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" />重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm()"
            v-hasPermi="['saas:contract:template:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" />新增模板
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-alert type="warning" :closable="false" class="mb-12px">
        <template #title>
          演示模板仅用于体验流程，正式使用请在模板设计器替换 PDF 底稿并到『印章管理』上传启用正式印章。
        </template>
      </el-alert>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="模板" min-width="240">
          <template #default="{ row }">
            <div class="cell-main">
              <!-- 有 PDF 才能点开预览；没上传的保持纯文本，避免点了没反应 -->
              <el-link v-if="row.pdfUrl" type="primary" underline="never" @click="openPreview(row)">
                {{ row.name }}
              </el-link>
              <span v-else>{{ row.name }}</span>
              <el-tag v-if="isDemoTemplate(row)" type="warning" size="small" class="demo-tag">演示模板</el-tag>
            </div>
            <div class="cell-sub">{{ row.description || row.templateNo || '—' }}</div>
          </template>
        </el-table-column>

        <el-table-column label="页数" width="80" align="center">
          <template #default="{ row }">{{ row.pageCount || 1 }}</template>
        </el-table-column>

        <el-table-column label="字段" width="90" align="center">
          <template #default="{ row }">
            <el-tag v-if="fieldCount(row) > 0" size="small" effect="light" type="success">
              {{ fieldCount(row) }} 个
            </el-tag>
            <span v-else class="cell-sub">未标注</span>
          </template>
        </el-table-column>

        <el-table-column label="标注底图" width="130" align="center">
          <template #default="{ row }">
            <span :class="{ 'warn-text': imageCount(row) < (row.pageCount || 1) }">
              {{ imageCount(row) }} / {{ row.pageCount || 1 }} 页
            </span>
          </template>
        </el-table-column>

        <el-table-column label="创建时间" width="170">
          <template #default="{ row }">
            {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
          </template>
        </el-table-column>

        <el-table-column label="操作" width="300" align="center" fixed="right">
          <template #default="{ row }">
            <!-- 查看只要求 query 权限：之前三个按钮全要 update/delete，
                 只有查询权限的人对着列表什么都点不开 -->
            <el-button
              link
              type="primary"
              @click="openPreview(row)"
              v-hasPermi="['saas:contract:template:query']"
            >
              查看
            </el-button>
            <el-button
              link
              type="primary"
              @click="openDesigner(row.id)"
              v-hasPermi="['saas:contract:template:update']"
            >
              字段标注
            </el-button>
            <el-button
              link
              type="primary"
              @click="openForm(row)"
              v-hasPermi="['saas:contract:template:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:contract:template:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <Pagination
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        :total="total"
        @pagination="getList"
      />
    </ContentWrap>

    <TemplateForm ref="formRef" @success="handleFormSuccess" />
    <TemplateDesigner ref="designerRef" @success="getList" />
    <TemplatePreview ref="previewRef" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { formatDate } from '@/utils/formatTime'
import {
  deleteTemplate,
  getTemplatePage,
  type ContractTemplateVO
} from '@/api/saas/contract'
import { parseBaseImages, parseFields } from '../shared'
import TemplateForm from './TemplateForm.vue'
import TemplateDesigner from './TemplateDesigner.vue'
import TemplatePreview from './TemplatePreview.vue'

defineOptions({ name: 'SaasContractTemplate' })

useTitle('合同模板')

const message = useMessage()
const loading = ref(false)
const list = ref<ContractTemplateVO[]>([])
const total = ref(0)
const formRef = ref()
const designerRef = ref()
const previewRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  name: undefined as string | undefined
})

/**
 * 演示模板判定：名称/描述含「演示」、编号 MB-DEMO 开头，或内置演示模板 id=107001。
 * 命中任一即标「演示模板」，避免被当成正式合同底稿直接使用。
 */
const isDemoTemplate = (row: ContractTemplateVO) =>
  row.id === 107001 ||
  !!row.name?.includes('演示') ||
  !!row.description?.includes('演示') ||
  !!row.templateNo?.startsWith('MB-DEMO')

// 列表拿到的是 JSON 字符串，数一下就知道标注过没有
const fieldCount = (row: ContractTemplateVO) => parseFields(row.fields).length
const imageCount = (row: ContractTemplateVO) => Object.keys(parseBaseImages(row.baseImages)).length

const getList = async () => {
  loading.value = true
  try {
    const data = await getTemplatePage(queryParams)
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
  queryParams.name = undefined
  handleQuery()
}

const openForm = (row?: ContractTemplateVO) => {
  formRef.value.open(row)
}

/** 新建完直接进标注，少一步点击；编辑完则留在列表 */
const handleFormSuccess = async (payload: { id?: number; isCreate: boolean }) => {
  await getList()
  if (payload.isCreate && payload.id) {
    designerRef.value.open(payload.id)
  }
}

const openDesigner = (id: number) => {
  designerRef.value.open(id)
}

const openPreview = (row: ContractTemplateVO) => {

  previewRef.value.open(row)
}

const handleDelete = async (row: ContractTemplateVO) => {
  await message.delConfirm(`确定删除模板「${row.name}」吗？已用该模板生成的合同不受影响。`)
  await deleteTemplate(row.id as number)
  message.success('删除成功')
  await getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.warn-text {
  color: var(--color-palette-d97706);
}

.demo-tag {
  margin-left: 8px;
}
</style>
