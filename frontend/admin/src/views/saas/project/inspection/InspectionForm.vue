<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog v-model="visible" :title="dialogTitle" width="820px" :close-on-click-modal="false" append-to-body>
    <!-- ============ 新建 / 编辑 ============ -->
    <el-form v-if="mode !== 'view'" ref="formRef" :model="form" :rules="rules" label-width="92px" v-loading="loading">
      <el-form-item label="项目" prop="projectId">
        <el-select v-model="form.projectId" placeholder="请选择项目" filterable class="w-full">
          <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="巡检类型" prop="type">
        <el-radio-group v-model="form.type">
          <el-radio :value="1">定期巡检</el-radio>
          <el-radio :value="2">专项巡检</el-radio>
          <el-radio :value="3">整改复检</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" placeholder="巡检范围 / 通知情况" />
      </el-form-item>
    </el-form>

    <!-- ============ 详情 / 录入 ============ -->
    <div v-else v-loading="loading">
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="巡检单号">{{ detail?.inspectionNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="INSPECTION_STATUS[detail?.status || 0]?.type || 'info'" effect="light" round>
            {{ detail?.statusLabel || INSPECTION_STATUS[detail?.status || 0]?.label }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="项目">{{ detail?.projectName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="巡检类型">
          {{ detail?.typeLabel || INSPECTION_TYPE[detail?.type || 0] || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="巡检人">{{ detail?.inspectorName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="巡检时间">
          {{ detail?.inspectTime ? formatDate(detail.inspectTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="不合格项数">{{ detail?.issueCount || 0 }}</el-descriptions-item>
        <el-descriptions-item label="结论">{{ detail?.conclusion || '—' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail?.remark || '—' }}</el-descriptions-item>
      </el-descriptions>

      <!-- 待巡检：现场录巡检项。合格的直接过，不合格的必须填整改期限 -->
      <div v-if="detail?.status === 1" class="block">
        <div class="block-title">
          <span><Icon icon="ep:edit-pen" class="mr-5px" />巡检项录入</span>
          <el-button size="small" plain @click="addItem"><Icon icon="ep:plus" class="mr-4px" />添加巡检项</el-button>
        </div>
        <el-empty v-if="items.length === 0" description="还没有巡检项，点「添加巡检项」开始" :image-size="60" />
        <div v-for="(item, i) in items" :key="i" class="item-card">
          <div class="item-head">
            <el-input v-model="item.name" maxlength="64" placeholder="巡检项名称，如「线管固定间距」" class="!w-260px" />
            <el-radio-group v-model="item.qualified">
              <el-radio value="yes">合格</el-radio>
              <el-radio value="no">不合格</el-radio>
            </el-radio-group>
            <el-date-picker
              v-if="item.qualified === 'no'"
              v-model="item.dueDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="整改期限"
              class="!w-140px"
            />
            <el-button link type="danger" @click="removeItem(i)"><Icon icon="ep:delete" /></el-button>
          </div>
          <el-input v-model="item.remark" maxlength="300" placeholder="备注 / 不合格描述（会作为整改要求）" class="!mt-8px" />
          <UploadImgs v-model="item.photos" :limit="3" class="!mt-8px" />
        </div>
        <el-row :gutter="12" class="!mt-10px">
          <el-col :span="12">
            <el-input v-model="submitForm.inspectorName" maxlength="64" placeholder="巡检人（可填外部监理）" />
          </el-col>
          <el-col :span="12">
            <el-date-picker
              v-model="submitForm.inspectTime"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="巡检时间，留空取当前"
              class="w-full"
            />
          </el-col>
        </el-row>
        <el-input
          v-model="submitForm.conclusion"
          maxlength="200"
          class="!mt-10px"
          placeholder="结论说明（可留空），如「整体合格，线管间距需整改」"
        />
        <div class="hint">
          <Icon icon="ep:info-filled" class="mr-4px" />
          提交后不合格项会自动生成整改项，条目不可再修改
        </div>
      </div>

      <!-- 已提交：只看巡检项 -->
      <div v-if="detail && detail.status !== 1" class="block">
        <div class="block-title"><Icon icon="ep:list" class="mr-5px" />巡检项</div>
        <el-table :data="detail?.items || []" size="small" class="saas-table">
          <el-table-column label="巡检项" min-width="160" prop="name" />
          <el-table-column label="结果" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.qualified ? 'success' : 'danger'" effect="light" size="small">
                {{ row.qualified ? '合格' : '不合格' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">{{ row.remark || '—' }}</template>
          </el-table-column>
          <el-table-column label="照片" width="90" align="center">
            <template #default="{ row }">
              <span class="cell-sub">{{ (row.photos || []).length }} 张</span>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
      </div>

      <!-- 整改项：不合格项的后续，逐条推进（列表与推进动作在子组件里） -->
      <InspectionIssueList :issues="detail?.issues || []" @done="reload" />
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button v-if="mode !== 'view'" type="primary" :loading="saving" @click="saveForm">
        {{ mode === 'create' ? '创建巡检单' : '保存' }}
      </el-button>
      <el-button
        v-if="detail?.status === 1"
        type="primary"
        :loading="saving"
        @click="handleSubmit"
        v-hasPermi="['saas:project:inspection:submit']"
      >
        提交巡检结果
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { formatDate } from '@/utils/formatTime'
import {
  INSPECTION_STATUS,
  INSPECTION_TYPE,
  getInspection,
  createInspection,
  updateInspection,
  submitInspection,
  type InspectionVO
} from '@/api/saas/project'
import InspectionIssueList from './InspectionIssueList.vue'

defineOptions({ name: 'ProjectInspectionForm' })

defineProps<{ projectList: any[] }>()
const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const mode = ref<'create' | 'edit' | 'view'>('create')
const detail = ref<InspectionVO | null>(null)
const formRef = ref()

const form = ref<{ id?: string | number; projectId?: string | number; type: number; remark: string }>({
  projectId: undefined,
  type: 1,
  remark: ''
})

const rules = {
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  type: [{ required: true, message: '请选择巡检类型', trigger: 'change' }]
}

/**
 * 录巡检项时的本地行类型
 *
 * 不用 InspectionItemVO 直接当表单模型：它的 photos / remark 是可选的，
 * 而 UploadImgs 的 v-model 要 string[]、el-input 要 string，undefined 过不了类型检查。
 *
 * qualified 本地用三态字符串（yes / no / null），不直接绑布尔：el-radio 的原生 input
 * 会把布尔 value 序列化成字符串 "true"/"false" 再回写 v-model，typeof 就不再是 boolean，
 * 提交前再统一映射成真正的 Boolean 给后端。
 */
type QualifiedChoice = 'yes' | 'no' | null
type ItemRow = { name: string; qualified: QualifiedChoice; remark: string; photos: string[]; dueDate?: string }

const items = ref<ItemRow[]>([])
const submitForm = ref<{ inspectorName: string; inspectTime?: string; conclusion: string }>({
  inspectorName: '',
  conclusion: ''
})

const dialogTitle = computed(() => {
  if (mode.value === 'create') return '新建巡检单'
  if (mode.value === 'edit') return '编辑巡检单'
  return '巡检单详情'
})

const addItem = () => {
  items.value.push({ name: '', qualified: null, remark: '', photos: [] })
}

const removeItem = (index: number) => {
  items.value.splice(index, 1)
}

const open = async (m: 'create' | 'edit' | 'view', id?: string | number) => {
  mode.value = m
  visible.value = true
  detail.value = null
  items.value = []
  submitForm.value = { inspectorName: '', conclusion: '' }
  formRef.value?.clearValidate()
  if (m === 'create') {
    form.value = { projectId: undefined, type: 1, remark: '' }
    return
  }
  loading.value = true
  try {
    const data = await getInspection(id as string | number)
    detail.value = data
    form.value = { id: data.id, projectId: data.projectId, type: data.type, remark: data.remark || '' }
    submitForm.value = {
      inspectorName: data.inspectorName || '',
      conclusion: data.conclusion || ''
    }
    if (data.status === 1) {
      // 待巡检的单子：把已存的项铺进编辑器（可能是上次没提交就关掉的草稿）
      items.value = (data.items || []).map((item) => ({
        name: item.name || '',
        qualified: item.qualified == null ? null : item.qualified ? 'yes' : 'no',
        remark: item.remark || '',
        photos: item.photos || [],
        dueDate: item.dueDate
      }))
      if (items.value.length === 0) addItem()
    }
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const saveForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  saving.value = true
  try {
    const payload = {
      projectId: form.value.projectId as string | number,
      type: form.value.type,
      remark: form.value.remark || undefined
    }
    if (mode.value === 'create') {
      const id = await createInspection(payload)
      message.success('巡检单已创建，可在详情里录入巡检项')
      visible.value = false
      emit('success')
      // 创建后直接进详情录入，省一次点击（与盘点单「建完进录入」同一套）
      await open('view', id as string | number)
    } else {
      await updateInspection({ id: form.value.id as string | number, ...payload })
      message.success('已保存')
      visible.value = false
      emit('success')
    }
  } finally {
    saving.value = false
  }
}

const handleSubmit = async () => {
  if (!detail.value) return
  // 「填了名称 + 标了合格/不合格」才算一条有效巡检项；有遗漏直接拒绝，不让后端返回第几个错了
  const valid = items.value.filter((item) => item.name.trim() && item.qualified !== null)
  if (valid.length === 0) {
    message.error('至少录入一个巡检项，并标记是否合格')
    return
  }
  if (valid.length !== items.value.length) {
    message.error('有巡检项未填名称或未标记是否合格')
    return
  }
  // 本地三态字符串 → 后端真正的 Boolean；不合格项才带整改期限
  const payloadItems = valid.map((item) => ({
    name: item.name.trim(),
    qualified: item.qualified === 'yes',
    remark: item.remark || undefined,
    photos: item.photos || [],
    dueDate: item.qualified === 'no' ? item.dueDate : undefined
  }))
  await message.confirm('提交巡检结果？提交后巡检项不可修改，不合格项会自动生成整改项。', '提交巡检')
  saving.value = true
  try {
    await submitInspection({
      id: detail.value.id,
      inspectorName: submitForm.value.inspectorName || undefined,
      inspectTime: submitForm.value.inspectTime || undefined,
      conclusion: submitForm.value.conclusion || undefined,
      items: payloadItems
    })
    message.success('巡检结果已提交')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

/** 整改项变动后重新拉一次详情：父单状态（有整改项 → 整改完成）由服务端推进，前端不自己算 */
const reload = async () => {
  if (!detail.value) return
  detail.value = await getInspection(detail.value.id)
  emit('success')
}
</script>

<style lang="scss" scoped>
.block {
  margin-top: 16px;
}

.block-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 12px;
}

.item-card {
  padding: 12px;
  margin-bottom: 12px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px solid var(--border-base, var(--color-palette-f0f1f6));
}

.item-head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.hint {
  display: flex;
  align-items: center;
  margin-top: 12px;
  font-size: 12px;
  color: var(--color-palette-d97706);
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

:deep(.el-dialog__body) {
  max-height: 70vh;
  overflow-y: auto;
}
</style>
