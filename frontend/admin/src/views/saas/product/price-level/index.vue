<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="price-level-page">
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
            placeholder="等级名称"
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
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 个价格等级
          <span class="sub-hint">折扣率 0.85 表示八五折；默认等级用于客户未指定等级时的取价</span>
        </div>
        <el-button v-if="canCreate" type="primary" @click="openForm()">
          <Icon icon="ep:plus" class="mr-5px" /> 新增等级
        </el-button>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" empty-text="暂无价格等级">
        <el-table-column label="名称" min-width="160">
          <template #default="{ row }">
            <span class="cell-main">{{ row.name }}</span>
            <el-tag v-if="row.isDefault" size="small" type="success" class="ml-6px">默认</el-tag>
            <div class="cell-sub">{{ row.code }}</div>
          </template>
        </el-table-column>
        <el-table-column label="折扣率" width="110" align="right">
          <template #default="{ row }">{{ discountText(row.discountRate) }}</template>
        </el-table-column>
        <el-table-column label="排序" width="90" align="center" prop="sort" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status === 0"
              :disabled="!canUpdate"
              @change="(val) => handleStatusChange(row, Boolean(val))"
            />
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="180" show-overflow-tooltip prop="remark" />
        <el-table-column label="操作" width="150" align="center" fixed="right">
          <template #default="{ row }">
            <el-button v-if="canUpdate" link type="primary" @click="openForm(row)">编辑</el-button>
            <el-button v-if="canDelete" link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="formData.id ? '编辑价格等级' : '新增价格等级'" width="480px">
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="90px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="formData.name" maxlength="64" placeholder="如：VIP 客户价" />
        </el-form-item>
        <el-form-item label="编码" prop="code">
          <el-input
            v-model="formData.code"
            maxlength="32"
            placeholder="租户内唯一，自动转大写"
            :disabled="!!formData.id"
          />
        </el-form-item>
        <el-form-item label="折扣率" prop="discountRate">
          <el-input-number
            v-model="formData.discountRate"
            :min="0.01"
            :max="1"
            :step="0.01"
            :precision="2"
            class="!w-full"
          />
          <div class="form-hint">0.85 = 八五折，作用于产品最低零售价</div>
        </el-form-item>
        <el-form-item label="默认等级" prop="isDefault">
          <el-switch v-model="formData.isDefault" />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="formData.sort" :min="0" :max="9999" class="!w-full" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="formData.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, onMounted } from 'vue'
import { checkPermi } from '@/utils/permission'
import {
  getPriceLevelPage,
  createPriceLevel,
  updatePriceLevel,
  updatePriceLevelStatus,
  deletePriceLevel,
  type PriceLevelVO
} from '@/api/saas/product'

defineOptions({ name: 'SaasProductPriceLevel' })

const message = useMessage()
const { t } = useI18n()

const canCreate = computed(() => checkPermi(['saas:product:price-level:create']))
const canUpdate = computed(() => checkPermi(['saas:product:price-level:update']))
const canDelete = computed(() => checkPermi(['saas:product:price-level:delete']))

const loading = ref(false)
const list = ref<PriceLevelVO[]>([])
const total = ref(0)

const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  name: '',
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getPriceLevelPage(queryParams)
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
  queryParams.name = ''
  queryParams.status = undefined
  handleQuery()
}

const discountText = (rate?: number) => {
  if (rate == null) return '—'
  return (Number(rate) * 10).toFixed(2).replace(/0+$/, '').replace(/\.$/, '') + ' 折'
}

// ==================== 新增 / 编辑 ====================

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref()
const formData = reactive<PriceLevelVO>({
  id: undefined,
  name: '',
  code: '',
  discountRate: 1,
  isDefault: false,
  sort: 0,
  remark: ''
})

const rules = {
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }],
  code: [
    { required: true, message: '请输入编码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_-]{1,32}$/, message: '仅支持字母、数字、下划线和中划线', trigger: 'blur' }
  ],
  discountRate: [{ required: true, message: '请输入折扣率', trigger: 'blur' }]
}

const openForm = (row?: any) => {
  Object.assign(formData, {
    id: row?.id,
    name: row?.name || '',
    code: row?.code || '',
    discountRate: row?.discountRate ?? 1,
    isDefault: row?.isDefault ?? false,
    sort: row?.sort ?? 0,
    remark: row?.remark || ''
  })
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

const handleSubmit = async () => {
  await formRef.value.validate()
  submitting.value = true
  try {
    if (formData.id) {
      await updatePriceLevel({ ...formData })
      message.success('修改成功')
    } else {
      await createPriceLevel({ ...formData })
      message.success('新增成功')
    }
    dialogVisible.value = false
    await getList()
  } finally {
    submitting.value = false
  }
}

const handleStatusChange = async (row: any, enabled: boolean) => {
  try {
    await updatePriceLevelStatus(row.id!, enabled ? 0 : 1)
    row.status = enabled ? 0 : 1
    message.success(enabled ? '已启用' : '已停用')
  } catch {
    // 失败时保持原状态（开关是 :model-value 受控）
  }
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除价格等级「${row.name}」？`)
  await deletePriceLevel(row.id!)
  message.success(t('common.delSuccess'))
  await getList()
}

onMounted(getList)
</script>

<style scoped>
.price-level-page :deep(.toolbar-row) {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  gap: 12px;
}
.price-level-page :deep(.left-hint) {
  color: var(--el-text-color-regular);
  font-size: 13px;
}
.price-level-page :deep(.sub-hint) {
  margin-left: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.price-level-page :deep(.cell-main) {
  font-weight: 500;
}
.price-level-page :deep(.cell-sub) {
  margin-top: 2px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.price-level-page :deep(.form-hint) {
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
