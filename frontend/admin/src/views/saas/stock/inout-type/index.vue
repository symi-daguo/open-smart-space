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
        <el-form-item label="名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="名称关键字"
            clearable
            class="!w-180px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="编码" prop="code">
          <el-input
            v-model="queryParams.code"
            placeholder="如 IN / RETURN_IN"
            clearable
            class="!w-180px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="方向" prop="direction">
          <el-select v-model="queryParams.direction" placeholder="全部" clearable class="!w-140px">
            <el-option label="入库方向" :value="1" />
            <el-option label="出库方向" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-120px">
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
            v-hasPermi="['saas:stock:inouttype:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增类型
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 个类型
          <span class="sub-hint">
            编码会写进库存流水的 biz_type；内置类型不可删除、编码不可修改，只能停用
          </span>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="类型" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">
              {{ row.name }}
              <el-tag v-if="row.builtIn" size="small" type="info" class="ml-6px">内置</el-tag>
            </div>
            <div class="cell-sub">编码：{{ row.code }}</div>
          </template>
        </el-table-column>
        <el-table-column label="方向" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.direction === 1 ? 'success' : 'warning'" effect="plain" size="small">
              {{ STOCK_INOUT_DIRECTION[row.direction] || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="排序" width="80" align="center">
          <template #default="{ row }">
            <span class="num">{{ row.sort ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="启用" width="100" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status === 0"
              :disabled="!hasPermi"
              @change="(val: boolean) => handleStatusChange(row, val)"
            />
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170" align="center">
          <template #default="{ row }">
            <span class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" align="center">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="openForm('update', row)"
              v-hasPermi="['saas:stock:inouttype:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="!row.builtIn"
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:stock:inouttype:delete']"
            >
              删除
            </el-button>
            <span v-else class="cell-sub">不可删</span>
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

    <el-dialog
      v-model="dialogVisible"
      :title="formType === 'create' ? '新增出入库类型' : '编辑出入库类型'"
      width="520px"
      :close-on-click-modal="false"
      append-to-body
    >
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="90px" v-loading="formLoading">
        <el-form-item label="类型编码" prop="code">
          <el-input
            v-model="formData.code"
            :disabled="formData.builtIn === true"
            placeholder="如 RETURN_IN，写入流水的 biz_type"
            maxlength="32"
          />
          <div class="form-hint">
            内置类型的编码不可修改：历史流水按编码归类，改了就对不上号
          </div>
        </el-form-item>
        <el-form-item label="类型名称" prop="name">
          <el-input v-model="formData.name" placeholder="如 退货入库" maxlength="32" />
        </el-form-item>
        <el-form-item label="方向" prop="direction">
          <el-radio-group v-model="formData.direction">
            <el-radio :value="1">入库方向</el-radio>
            <el-radio :value="2">出库方向</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="formData.sort" :min="0" :precision="0" :controls="false" class="!w-120px" />
          <span class="form-hint inline">越小越靠前</span>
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
import { ref, reactive, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { checkPermi } from '@/utils/permission'
import {
  getInoutTypePage,
  createInoutType,
  updateInoutType,
  deleteInoutType,
  updateInoutTypeStatus,
  STOCK_INOUT_DIRECTION,
  type StockInoutTypeVO
} from '@/api/saas/stock'

defineOptions({ name: 'SaasStockInoutType' })

useTitle('出入库类型')

const message = useMessage()

const loading = ref(true)
const list = ref<StockInoutTypeVO[]>([])
const total = ref(0)
const queryFormRef = ref()

/** 启用开关要么可点要么完全不可点，不给「点了没反应」的中间态 */
const hasPermi = computed(() => checkPermi(['saas:stock:inouttype:update']))

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  code: undefined as string | undefined,
  direction: undefined as number | undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getInoutTypePage(queryParams)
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
  queryParams.code = undefined
  queryParams.direction = undefined
  queryParams.status = undefined
  handleQuery()
}

// ============ 表单 ============

const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref('create')
const formRef = ref()

const emptyForm = (): StockInoutTypeVO => ({
  id: undefined,
  code: '',
  name: '',
  direction: 1,
  builtIn: false,
  sort: 0,
  status: 0
})

const formData = ref<StockInoutTypeVO>(emptyForm())

const rules = {
  code: [{ required: true, message: '类型编码不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '类型名称不能为空', trigger: 'blur' }],
  direction: [{ required: true, message: '请选择方向', trigger: 'change' }]
}

const openForm = (type: string, row?: StockInoutTypeVO) => {
  dialogVisible.value = true
  formType.value = type
  formData.value = type === 'update' && row ? { ...row } : emptyForm()
  formRef.value?.clearValidate()
}

const submitForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  formLoading.value = true
  try {
    if (formType.value === 'create') {
      await createInoutType(formData.value)
      message.success('类型已新增')
    } else {
      await updateInoutType(formData.value)
      message.success('类型已更新')
    }
    dialogVisible.value = false
    await getList()
  } finally {
    formLoading.value = false
  }
}

// ============ 行操作 ============

const handleStatusChange = async (row: StockInoutTypeVO, enabled: boolean) => {
  const status = enabled ? 0 : 1
  if (status === 1) {
    await message.confirm(`停用「${row.name}」后，单据表单的下拉里将不再出现它（历史流水不受影响）。`)
  }
  await updateInoutTypeStatus(row.id as number, status)
  message.success(status === 0 ? '已启用' : '已停用')
  await getList()
}

const handleDelete = async (row: StockInoutTypeVO) => {
  await message.delConfirm(`确定删除类型「${row.name}」吗？已被流水使用的类型不能删除，只能停用。`)
  await deleteInoutType(row.id as number)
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

.num {
  font-variant-numeric: tabular-nums;
}

.form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  &.inline {
    margin: 0 0 0 12px;
  }
}
</style>
