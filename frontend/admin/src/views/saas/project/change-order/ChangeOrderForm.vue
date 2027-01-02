<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="dialogTitle"
    :width="dialogWidth"
    :close-on-click-modal="false"
    append-to-body
  >
    <!-- ============ 新建 / 编辑 ============ -->
    <el-form v-if="mode !== 'view'" ref="formRef" :model="form" :rules="rules" label-width="96px" v-loading="loading">
      <el-row :gutter="16">
        <el-col :span="12">
          <el-form-item label="项目" prop="projectId">
            <el-select v-model="form.projectId" placeholder="请选择项目" filterable class="w-full">
              <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="变更类型" prop="changeType">
            <el-select v-model="form.changeType" placeholder="请选择类型" class="w-full">
              <el-option
                v-for="(v, k) in CHANGE_ORDER_TYPE"
                :key="k"
                :label="v.label"
                :value="k"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="变更标题" prop="title">
            <el-input v-model="form.title" placeholder="如：主卧增加智能窗帘" maxlength="128" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="变更金额" prop="amount">
            <el-input-number
              v-model="form.amount"
              :precision="2"
              :step="100"
              :controls="false"
              class="w-full"
              placeholder="增项为正，减项可为负"
            />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="变更说明" prop="description">
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="2"
              maxlength="2000"
              placeholder="变更原因、涉及范围、现场情况等说明（可留空）"
            />
          </el-form-item>
        </el-col>
      </el-row>

      <div class="items-head">
        <span class="items-title">变更明细</span>
        <el-button type="primary" plain size="small" @click="addItem">
          <Icon icon="ep:plus" class="mr-4px" /> 添加明细
        </el-button>
      </div>
      <el-table :data="form.items" class="saas-table" size="small" :max-height="280">
        <el-table-column label="名称" min-width="130">
          <template #default="{ row }">
            <el-input v-model="row.name" placeholder="设备/服务名称" maxlength="64" />
          </template>
        </el-table-column>
        <el-table-column label="原型号" min-width="120">
          <template #default="{ row }">
            <el-input v-model="row.oldModel" placeholder="减项/换品牌" maxlength="64" />
          </template>
        </el-table-column>
        <el-table-column label="新型号" min-width="120">
          <template #default="{ row }">
            <el-input v-model="row.newModel" placeholder="增项/换品牌" maxlength="64" />
          </template>
        </el-table-column>
        <el-table-column label="数量" width="110">
          <template #default="{ row }">
            <el-input-number v-model="row.qty" :min="0" :precision="2" :controls="false" />
          </template>
        </el-table-column>
        <el-table-column label="金额" width="130">
          <template #default="{ row }">
            <el-input-number v-model="row.amount" :precision="2" :controls="false" />
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="130">
          <template #default="{ row }">
            <el-input v-model="row.remark" placeholder="可留空" maxlength="128" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" @click="removeItem($index)">
              <Icon icon="ep:delete" />
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </el-form>

    <!-- ============ 详情 ============ -->
    <div v-else v-loading="loading">
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="变更单号">{{ detail?.changeNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="statusTag(detail?.status)" effect="light" round>
            {{ detail?.statusLabel || CHANGE_ORDER_STATUS[detail?.status || 0]?.label || '—' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="项目">{{ detail?.projectName || '项目 #' + detail?.projectId }}</el-descriptions-item>
        <el-descriptions-item label="变更类型">
          {{ detail?.changeTypeLabel || CHANGE_ORDER_TYPE[detail?.changeType || '']?.label || detail?.changeType || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="变更金额">
          <span class="amount-text" :class="amountClass(detail?.amount)">{{ formatAmount(detail?.amount) }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="创建时间">
          {{ detail?.createTime ? formatDate(detail.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="变更说明" :span="2">{{ detail?.description || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="detail?.confirmTime" label="确认时间">
          {{ formatDate(detail.confirmTime, 'YYYY-MM-DD HH:mm') }}
        </el-descriptions-item>
        <el-descriptions-item v-if="detail?.confirmRemark" label="确认备注" :span="2">
          {{ detail.confirmRemark }}
        </el-descriptions-item>
      </el-descriptions>

      <div class="items-head">
        <span class="items-title">变更明细（{{ detail?.items?.length || 0 }}）</span>
      </div>
      <el-table v-if="detail?.items?.length" :data="detail.items" class="saas-table" size="small">
        <el-table-column label="名称" min-width="130" prop="name" />
        <el-table-column label="原型号" min-width="120" prop="oldModel" />
        <el-table-column label="新型号" min-width="120" prop="newModel" />
        <el-table-column label="数量" width="90" align="center">
          <template #default="{ row }">{{ row.qty ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="金额" width="120" align="right">
          <template #default="{ row }">
            <span :class="amountClass(row.amount)">{{ formatAmount(row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="120" prop="remark" />

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <div v-else class="empty-hint">暂无明细</div>

      <!-- 待客户确认时才出现结论区：结论一旦提交就是凭据，不给「先看看」的入口 -->
      <ChangeOrderConfirmBox
        v-if="detail?.status === 2"
        :order-id="detailId"
        :order-no="detail.changeNo"
        @success="onConfirmed"
      />
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button v-if="mode !== 'view'" type="primary" :loading="saving" @click="submitForm">
        {{ mode === 'create' ? '保存草稿' : '保存' }}
      </el-button>
      <el-button
        v-if="detail?.status === 1"
        type="primary"
        :loading="saving"
        @click="handleSubmit"
        v-hasPermi="['saas:project:change-order:update']"
      >
        提交确认
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { formatDate } from '@/utils/formatTime'
import {
  CHANGE_ORDER_TYPE,
  CHANGE_ORDER_STATUS,
  getChangeOrder,
  createChangeOrder,
  updateChangeOrder,
  submitChangeOrder,
  type ChangeOrderVO,
  type ChangeOrderItemVO
} from '@/api/saas/project/change-order'
import ChangeOrderConfirmBox from './ChangeOrderConfirmBox.vue'

defineOptions({ name: 'ProjectChangeOrderForm' })

const props = defineProps<{ projectList: any[] }>()
const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const mode = ref<'create' | 'edit' | 'view'>('create')
const detail = ref<ChangeOrderVO | null>(null)
const formRef = ref()

const dialogWidth = 'min(860px, 92vw)'
const detailId = computed(() => detail.value?.id || 0)

const form = ref<{
  id?: number
  projectId?: number | string
  title: string
  changeType: string
  amount: number | undefined
  description: string
  items: ChangeOrderItemVO[]
}>({
  projectId: undefined,
  title: '',
  changeType: 'add',
  amount: undefined,
  description: '',
  items: [emptyItem()]
})

const rules = {
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  changeType: [{ required: true, message: '请选择变更类型', trigger: 'change' }],
  title: [{ required: true, message: '请填写变更标题', trigger: 'blur' }]
}

const dialogTitle = computed(() => {
  if (mode.value === 'create') return '新建变更单'
  if (mode.value === 'edit') return '编辑变更单'
  return '变更单详情'
})

function emptyItem(): ChangeOrderItemVO {
  return { name: '', oldModel: '', newModel: '', qty: undefined, amount: undefined, remark: '' }
}

const addItem = () => form.value.items.push(emptyItem())

const removeItem = (index: number) => form.value.items.splice(index, 1)

const open = async (m: 'create' | 'edit' | 'view', id?: number | string) => {
  mode.value = m
  visible.value = true
  detail.value = null
  formRef.value?.clearValidate()
  if (m === 'create') {
    form.value = {
      projectId: undefined,
      title: '',
      changeType: 'add',
      amount: undefined,
      description: '',
      items: [emptyItem()]
    }
    return
  }
  loading.value = true
  try {
    const data = await getChangeOrder(id as number)
    detail.value = data
    form.value = {
      id: data.id,
      projectId: data.projectId,
      title: data.title,
      changeType: data.changeType || 'add',
      amount: data.amount == null ? undefined : Number(data.amount),
      description: data.description || '',
      items: (data.items || []).map((item) => ({
        name: item.name || '',
        oldModel: item.oldModel || '',
        newModel: item.newModel || '',
        qty: item.qty == null ? undefined : Number(item.qty),
        amount: item.amount == null ? undefined : Number(item.amount),
        remark: item.remark || ''
      }))
    }
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

/** 只提交 SaveReqVO 里有的字段，不带 status / 确认时间等只读字段 */
const buildPayload = () => ({
  id: form.value.id,
  projectId: form.value.projectId,
  title: form.value.title,
  changeType: form.value.changeType,
  amount: form.value.amount ?? 0,
  description: form.value.description || undefined,
  items: form.value.items
    .filter((row) =>
      row.name || row.oldModel || row.newModel || row.qty != null || row.amount != null
    )
    .map((row) => ({
      name: row.name || undefined,
      oldModel: row.oldModel || undefined,
      newModel: row.newModel || undefined,
      qty: row.qty,
      amount: row.amount,
      remark: row.remark || undefined
    }))
})

const submitForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  saving.value = true
  try {
    if (mode.value === 'create') {
      await createChangeOrder(buildPayload())
      message.success('变更单已创建（草稿），补齐明细后可提交确认')
    } else {
      await updateChangeOrder(buildPayload())
      message.success('已保存')
    }
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

const handleSubmit = async () => {
  if (!detail.value) return
  await message.confirm(`提交变更单「${detail.value.changeNo || detail.value.id}」给客户确认？提交后内容不可再改。`)
  saving.value = true
  try {
    await submitChangeOrder(detail.value.id)
    message.success('已提交客户确认')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

/** 结论由子组件提交，这里只负责关窗与刷新列表 */
const onConfirmed = () => {
  visible.value = false
  emit('success')
}

const statusTag = (status?: number) => CHANGE_ORDER_STATUS[status || 0]?.type || 'info'

const amountClass = (amount?: number | string) => {
  const n = Number(amount ?? 0)
  return n < 0 ? 'amount-negative' : 'amount-positive'
}

const formatAmount = (amount?: number | string) => {
  if (amount == null || amount === '') return '—'
  const n = Number(amount)
  if (Number.isNaN(n)) return '—'
  const sign = n > 0 ? '+' : ''
  return sign + n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
</script>

<style lang="scss" scoped>
.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 8px 0 12px;
}

.items-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.empty-hint {
  padding: 24px 0;
  text-align: center;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.amount-text {
  font-variant-numeric: tabular-nums;
}

.amount-positive {
  color: var(--el-color-success, var(--color-palette-10b981));
}

.amount-negative {
  color: var(--el-color-danger, var(--color-palette-ef4444));
}

:deep(.el-dialog__body) {
  max-height: 70vh;
  overflow-y: auto;
}

:deep(.el-input-number) {
  width: 100%;
}
</style>
