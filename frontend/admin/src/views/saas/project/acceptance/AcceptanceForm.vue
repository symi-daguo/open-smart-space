<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="dialogTitle"
    width="820px"
    :close-on-click-modal="false"
    append-to-body
  >
    <!-- ============ 新建 / 编辑 ============ -->
    <el-form v-if="mode !== 'view'" ref="formRef" :model="form" :rules="rules" label-width="96px" v-loading="loading">
      <el-row :gutter="16">
        <el-col :span="12">
          <el-form-item label="项目" prop="projectId">
            <el-select
              v-model="form.projectId"
              placeholder="请选择项目"
              filterable
              class="w-full"
              @change="handleProjectChange"
            >
              <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="验收阶段" prop="stageName">
            <el-select v-model="form.stageName" placeholder="先选项目" filterable class="w-full">
              <el-option v-for="s in stageOptions" :key="s" :label="s" :value="s" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="签字人" prop="signerName">
            <el-input v-model="form.signerName" placeholder="客户签字人姓名" maxlength="64" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="联系电话" prop="signerPhone">
            <el-input v-model="form.signerPhone" placeholder="客户电话" maxlength="32" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="验收时间" prop="acceptTime">
            <el-date-picker
              v-model="form.acceptTime"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="留空则提交时取当前时间"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="签字图片" prop="signImage">
            <UploadImg v-model="form.signImage" :file-size="5" />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="现场照片" prop="photos">
            <UploadImgs v-model="form.photos" :limit="9" />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="整改项" prop="reworkRemark">
            <el-input
              v-model="form.reworkRemark"
              type="textarea"
              :rows="2"
              maxlength="500"
              placeholder="结论为「整改 / 不通过」时必填，施工方按这份清单返工"
            />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="备注" prop="remark">
            <el-input v-model="form.remark" maxlength="200" placeholder="可留空" />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>

    <!-- ============ 详情 ============ -->
    <div v-else v-loading="loading">
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="验收单号">{{ detail?.acceptanceNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="ACCEPTANCE_STATUS[detail?.status || 0]?.type || 'info'" effect="light" round>
            {{ detail?.statusLabel || ACCEPTANCE_STATUS[detail?.status || 0]?.label }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="项目">{{ detail?.projectName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="验收阶段">{{ detail?.stageName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="签字人">{{ detail?.signerName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="联系电话">{{ detail?.signerPhone || '—' }}</el-descriptions-item>
        <el-descriptions-item label="验收时间">
          {{ detail?.acceptTime ? formatDate(detail.acceptTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="确认人">
          {{ detail?.confirmUserName || '—' }}
          <span v-if="detail?.confirmTime" class="cell-sub">
            · {{ formatDate(detail.confirmTime, 'YYYY-MM-DD HH:mm') }}
          </span>
        </el-descriptions-item>
        <el-descriptions-item label="整改项" :span="2">{{ detail?.reworkRemark || '—' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail?.remark || '—' }}</el-descriptions-item>
      </el-descriptions>

      <div v-if="signImageUrl || photoList.length" class="photo-row">
        <div v-if="signImageUrl" class="photo-item">
          <div class="photo-label">客户签字</div>
          <el-image :src="signImageUrl" :preview-src-list="[signImageUrl]" fit="cover" class="thumb" />
        </div>
        <div v-if="photoList.length" class="photo-item">
          <div class="photo-label">现场照片（{{ photoList.length }}）</div>
          <el-image
            v-for="(url, i) in photoList"
            :key="i"
            :src="url"
            :preview-src-list="photoList"
            :initial-index="i"
            fit="cover"
            class="thumb"
          />
        </div>
      </div>

      <!-- 待确认时才出现结论区：结论一旦提交就是凭据，不给「先看看」的入口 -->
      <AcceptanceConfirmBox
        v-if="detail?.status === 2"
        :acceptance-id="detailId"
        :default-rework="detail?.reworkRemark || ''"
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
        v-hasPermi="['saas:project:acceptance:submit']"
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
  ACCEPTANCE_STATUS,
  getAcceptance,
  getTaskMatrix,
  createAcceptance,
  updateAcceptance,
  submitAcceptance,
  type AcceptanceVO
} from '@/api/saas/project'
import AcceptanceConfirmBox from './AcceptanceConfirmBox.vue'

defineOptions({ name: 'ProjectAcceptanceForm' })

defineProps<{ projectList: any[] }>()
const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const mode = ref<'create' | 'edit' | 'view'>('create')
const detail = ref<AcceptanceVO | null>(null)
const stageOptions = ref<string[]>([])
const formRef = ref()

// 用 computed 取值而不是在模板里直接写 detail.photos：
// `detail?.photos && detail.photos.length` 这种写法 TS 收窄不到 detail 非空，
// 开 strict 后 vue-tsc 会报 Object is possibly null
const signImageUrl = computed(() => detail.value?.signImage || '')
const photoList = computed(() => detail.value?.photos || [])
const detailId = computed(() => detail.value?.id || 0)

/**
 * 表单字段全部给成必填的 string / string[]，不用 Partial<AcceptanceVO>：
 * UploadImg 的 v-model 是 string，传 string | undefined 过不了 vue-tsc 的类型检查。
 */
const form = ref<{
  id?: number
  projectId?: number
  stageName: string
  signerName: string
  signerPhone: string
  signImage: string
  photos: string[]
  reworkRemark: string
  acceptTime?: string
  remark: string
}>({
  projectId: undefined,
  stageName: '',
  signerName: '',
  signerPhone: '',
  signImage: '',
  photos: [],
  reworkRemark: '',
  acceptTime: undefined,
  remark: ''
})

const rules = {
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  stageName: [{ required: true, message: '请选择验收阶段', trigger: 'change' }]
}

const dialogTitle = computed(() => {
  if (mode.value === 'create') return '新建验收单'
  if (mode.value === 'edit') return '编辑验收单'
  return '验收单详情'
})

/** 阶段只能从项目施工矩阵里选：验收单要和 prj_task 的阶段对齐，手输会造出矩阵里没有的阶段 */
const handleProjectChange = async (projectId: number) => {
  form.value.stageName = ''
  stageOptions.value = []
  if (!projectId) return
  const matrix = await getTaskMatrix(projectId)
  stageOptions.value = (matrix?.stages || []).map((s: any) => s.stageName)
}

const open = async (m: 'create' | 'edit' | 'view', id?: number) => {
  mode.value = m
  visible.value = true
  detail.value = null
  formRef.value?.clearValidate()
  if (m === 'create') {
    form.value = { projectId: undefined, stageName: '', signerName: '', signerPhone: '', signImage: '', photos: [], reworkRemark: '', remark: '' }
    stageOptions.value = []
    return
  }
  loading.value = true
  try {
    const data = await getAcceptance(id as number)
    detail.value = data
    form.value = {
      id: data.id,
      projectId: data.projectId,
      stageName: data.stageName,
      signerName: data.signerName || '',
      signerPhone: data.signerPhone || '',
      signImage: data.signImage || '',
      photos: data.photos || [],
      reworkRemark: data.reworkRemark || '',
      acceptTime: data.acceptTime,
      remark: data.remark || ''
    }
    if (data.projectId) {
      const matrix = await getTaskMatrix(data.projectId)
      stageOptions.value = (matrix?.stages || []).map((s: any) => s.stageName)
    }
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

/**
 * 只提交 SaveReqVO 里有的字段
 *
 * 直接把 form 整个发出去会把 status / acceptTime 之外的只读字段也带上，
 * 后端一旦开了「未知字段报错」，改一次单据就 400。
 */
const buildPayload = () => ({
  id: form.value.id,
  projectId: form.value.projectId as number,
  stageName: form.value.stageName as string,
  signerName: form.value.signerName || undefined,
  signerPhone: form.value.signerPhone || undefined,
  signImage: form.value.signImage || undefined,
  photos: form.value.photos || [],
  reworkRemark: form.value.reworkRemark || undefined,
  acceptTime: form.value.acceptTime || undefined,
  remark: form.value.remark || undefined
})

const submitForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  saving.value = true
  try {
    if (mode.value === 'create') {
      await createAcceptance(buildPayload())
      message.success('验收单已创建（草稿），补齐现场信息后可提交确认')
    } else {
      await updateAcceptance(buildPayload())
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
  await message.confirm(`提交验收单「${detail.value.acceptanceNo}」给项目经理确认？提交后内容不可再改。`)
  saving.value = true
  try {
    await submitAcceptance(detail.value.id)
    message.success('已提交确认')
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
</script>

<style lang="scss" scoped>
.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-left: 4px;
}

.photo-row {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 16px;
}

.photo-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-bottom: 8px;
}

.thumb {
  width: 84px;
  height: 84px;
  border-radius: 8px;
  margin-right: 8px;
  border: 1px solid var(--border-base, var(--color-palette-f0f1f6));
}

:deep(.el-dialog__body) {
  max-height: 70vh;
  overflow-y: auto;
}
</style>
