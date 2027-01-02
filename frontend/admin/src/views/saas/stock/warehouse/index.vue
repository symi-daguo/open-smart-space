<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="stock-page">
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
        <el-form-item label="仓库名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="名称关键字"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option label="启用" :value="0" />
            <el-option label="停用" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm('create')"
            v-hasPermi="['saas:stock:warehouse:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增仓库
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 个仓库
          <span class="sub-hint">默认仓用于入库/出库表单的初始选中，全公司只有一个</span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="仓库" min-width="240">
          <template #default="{ row }">
            <div class="cell-main">
              {{ row.name }}
              <el-tag v-if="row.isDefault" size="small" type="success" class="ml-6px">
                默认仓
              </el-tag>
            </div>
            <div class="cell-sub">{{ row.address || '未填写地址' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="仓管员编号" width="120" align="center">
          <template #default="{ row }">
            <span>{{ row.managerId || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'" effect="light" round>
              {{ row.status === 0 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170" align="center">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" align="center">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="openForm('update', row.id)"
              v-hasPermi="['saas:stock:warehouse:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="!row.isDefault"
              link
              type="success"
              @click="handleSetDefault(row)"
              v-hasPermi="['saas:stock:warehouse:update']"
            >
              设默认
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:stock:warehouse:delete']"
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
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- 仓库表单：字段不多，直接内联在页面里，不单独开文件 -->
    <el-dialog
      v-model="dialogVisible"
      :title="formType === 'create' ? '新增仓库' : '编辑仓库'"
      width="560px"
      :close-on-click-modal="false"
      append-to-body
    >
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="96px" v-loading="formLoading">
        <el-form-item label="仓库名称" prop="name">
          <el-input v-model="formData.name" placeholder="例如：示例总仓" maxlength="64" />
        </el-form-item>
        <el-form-item label="地址" prop="address">
          <el-input v-model="formData.address" placeholder="仓库所在地址" maxlength="255" />
        </el-form-item>
        <el-form-item label="仓管员编号" prop="managerId">
          <el-input v-model.number="formData.managerId" placeholder="系统用户编号，可留空" />
        </el-form-item>
        <el-form-item label="默认仓库" prop="isDefault">
          <el-switch v-model="formData.isDefault" />
          <span class="form-hint">打开后其他仓库的默认标记会被自动清掉</span>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="formData.status">
            <el-radio :value="0">启用</el-radio>
            <el-radio :value="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">再想想</el-button>
        <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  getWarehousePage,
  createWarehouse,
  updateWarehouse,
  deleteWarehouse,
  setDefaultWarehouse,
  type WarehouseVO
} from '@/api/saas/stock'

defineOptions({ name: 'SaasStockWarehouse' })

useTitle('仓库管理')

const message = useMessage()

const loading = ref(true)
const list = ref<WarehouseVO[]>([])
const total = ref(0)
const queryFormRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getWarehousePage(queryParams)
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
  queryParams.status = undefined
  handleQuery()
}

// ============ 表单 ============

const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref('create')
const formRef = ref()

const emptyForm = (): WarehouseVO => ({
  id: undefined,
  name: '',
  address: '',
  managerId: undefined,
  isDefault: false,
  status: 0
})

const formData = ref<WarehouseVO>(emptyForm())

const rules = reactive({
  name: [{ required: true, message: '仓库名称不能为空', trigger: 'blur' }]
})

const openForm = (type: string, id?: number) => {
  dialogVisible.value = true
  formType.value = type
  formData.value = emptyForm()
  formRef.value?.resetFields()
  if (type === 'update' && id) {
    const row = list.value.find((item) => item.id === id)
    if (row) {
      formData.value = { ...row }
    }
  }
}

const submitForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  formLoading.value = true
  try {
    if (formType.value === 'create') {
      await createWarehouse(formData.value)
      message.success('仓库创建成功')
    } else {
      await updateWarehouse(formData.value)
      message.success('仓库更新成功')
    }
    dialogVisible.value = false
    await getList()
  } finally {
    formLoading.value = false
  }
}

// ============ 行操作 ============

const handleSetDefault = async (row: WarehouseVO) => {
  await message.confirm(`确定把「${row.name}」设为默认仓库吗？`)
  await setDefaultWarehouse(row.id!)
  message.success('已设为默认仓库')
  await getList()
}

const handleDelete = async (row: WarehouseVO) => {
  await message.delConfirm(`确定删除仓库「${row.name}」吗？有库存的仓库不允许删除`)
  await deleteWarehouse(row.id!)
  message.success('删除成功')
  await getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.stock-page {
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

.form-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
