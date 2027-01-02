<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <ContentWrap>
    <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
      <el-form-item label="材料名称" prop="name">
        <el-input v-model="queryParams.name" placeholder="名称关键字" clearable class="!w-200px" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="型号" prop="model">
        <el-input v-model="queryParams.model" placeholder="型号" clearable class="!w-160px" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="分类" prop="category">
        <el-select v-model="queryParams.category" placeholder="全部" clearable class="!w-140px">
          <el-option v-for="c in CATEGORY_PRESET" :key="c" :label="c" :value="c" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-120px">
          <el-option label="有效" :value="0" />
          <el-option label="停用" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
        <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:plan:create']">
          <Icon icon="ep:plus" class="mr-5px" /> 新增材料
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap>
    <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
      <el-table-column label="材料" min-width="220">
        <template #default="{ row }">
          <div class="cell-main">{{ row.name }}</div>
          <div class="cell-sub">{{ row.model || '—' }} · {{ row.spec || '无规格' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="分类" min-width="96">
        <template #default="{ row }">{{ row.category || '—' }}</template>
      </el-table-column>
      <el-table-column label="单位" min-width="76" align="center">
        <template #default="{ row }">{{ row.unit || '—' }}</template>
      </el-table-column>
      <el-table-column label="成本价" min-width="110" align="right" class-name="tabular-nums">
        <template #default="{ row }">
          <span class="price-cost">¥{{ fmt(row.costPrice) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="售价" min-width="110" align="right" class-name="tabular-nums">
        <template #default="{ row }">
          <span class="price-market">¥{{ fmt(row.salePrice) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" min-width="84" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'success' : 'info'" effect="light" round>
            {{ row.status === 0 ? '有效' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm('update', row.id)" v-hasPermi="['saas:plan:update']">
            编辑
          </el-button>
          <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['saas:plan:delete']">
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

  <MaterialForm ref="formRef" @success="getList" />
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { getMaterialPage, deleteMaterial } from '@/api/saas/plan/material'
import MaterialForm from './MaterialForm.vue'

defineOptions({ name: 'MaterialLibrary' })

const CATEGORY_PRESET = ['线缆', '管材', '支架', '辅材']

const message = useMessage()
const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const formRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  model: undefined as string | undefined,
  category: undefined as string | undefined,
  status: undefined as number | undefined
})

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const getList = async () => {
  loading.value = true
  try {
    const d = await getMaterialPage(queryParams)
    list.value = d.list || []
    total.value = d.total || 0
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
  queryParams.model = undefined
  queryParams.category = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (type: 'create' | 'update', id?: string) => {
  formRef.value.open(type, id)
}

const handleDelete = async (row: any) => {
  await message.delConfirm(
    `确定删除材料「${row.name}」吗？被方案引用的材料不能删除，请改用「停用」。`
  )
  await deleteMaterial(row.id)
  message.success('删除成功')
  await getList()
}

onMounted(() => {
  getList()
})

defineExpose({ getList })
</script>

<style lang="scss" scoped>
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.price-market {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.price-cost {
  color: var(--warning-text);
  font-weight: 500;
}
</style>
