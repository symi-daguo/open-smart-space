<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="supplier-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="公司名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="供应商名称"
            clearable
            class="!w-220px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="联系人" prop="contactName">
          <el-input
            v-model="queryParams.contactName"
            placeholder="联系人"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="电话" prop="contactPhone">
          <el-input
            v-model="queryParams.contactPhone"
            placeholder="电话片段"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in SUPPLIER_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm()" v-hasPermi="['saas:purchase-supplier:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建供应商
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="公司名称" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div v-if="row.address" class="cell-sub">{{ row.address }}</div>
          </template>
        </el-table-column>
        <el-table-column label="联系人" width="140">
          <template #default="{ row }">
            <div>{{ row.contactName || '—' }}</div>
            <div v-if="row.contactPhone" class="cell-sub">{{ row.contactPhone }}</div>
          </template>
        </el-table-column>
        <el-table-column label="税号" prop="taxNo" width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.taxNo || '—' }}</template>
        </el-table-column>
        <el-table-column label="开户账号" prop="bankAccount" width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.bankAccount || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="SUPPLIER_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ SUPPLIER_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="备注" prop="remark" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">{{ row.remark || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm(row.id)" v-hasPermi="['saas:purchase-supplier:update']">
              编辑
            </el-button>
            <el-button
              link
              :type="row.status === 0 ? 'warning' : 'success'"
              @click="handleToggleStatus(row)"
              v-hasPermi="['saas:purchase-supplier:disable']"
            >
              {{ row.status === 0 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['saas:purchase-supplier:delete']">
              删除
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

    <SupplierForm ref="formRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { SUPPLIER_STATUS, getSupplierPage, deleteSupplier, updateSupplierStatus } from '@/api/saas/purchase'
import SupplierForm from './SupplierForm.vue'

defineOptions({ name: 'SaasPurchaseSupplier' })

useTitle('采购管理')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const formRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined,
  contactName: undefined,
  contactPhone: undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getSupplierPage(queryParams)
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
  queryParams.name = undefined
  queryParams.contactName = undefined
  queryParams.contactPhone = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (id?: number) => {
  formRef.value.open(id)
}

/** 停用而不是删除：历史采购单还要显示供应商名字 */
const handleToggleStatus = async (row: any) => {
  const target = row.status === 0 ? 1 : 0
  const action = target === 1 ? '停用' : '启用'
  await message.confirm(`确定${action}供应商「${row.name}」吗？${target === 1 ? '停用后新建采购单时不再可选。' : ''}`)
  await updateSupplierStatus(row.id, target)
  message.success(`${action}成功`)
  await getList()
}

const handleDelete = async (row: any) => {
  await message.delConfirm(
    `确定删除供应商「${row.name}」吗？如果该供应商已有采购单，请改用停用。`
  )
  await deleteSupplier(row.id)
  message.success('删除成功')
  await getList()
}

onMounted(() => {
  getList()
})
</script>

<style lang="scss" scoped>
.supplier-page {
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
</style>
