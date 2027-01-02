<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    title="项目签约"
    width="min(760px, calc(100vw - 32px))"
    :close-on-click-modal="false"
    append-to-body
    destroy-on-close
    @closed="onClosed"
  >
    <!-- 顶部：三个步骤 + 项目名，让用户始终知道「在给哪个项目签」 -->
    <div class="sign-head">
      <div class="sign-project">{{ project?.name || '—' }}</div>
      <div class="sign-sub">
        {{ project?.projectNo || '—' }}
        <span v-if="project?.customerName"> · {{ project.customerName }}</span>
      </div>
    </div>

    <el-steps v-if="!result" :active="step" align-center finish-status="success" class="sign-steps">
      <el-step title="选择模板" />
      <el-step title="填写内容" />
      <el-step title="确认签约" />
    </el-steps>

    <div v-loading="loading" class="sign-body">
      <!-- 第一步：选模板 -->
      <div v-if="!result && step === 0">
        <el-form label-width="92px">
          <el-form-item label="合同模板" required>
            <el-select
              v-model="templateId"
              placeholder="选择合同模板"
              filterable
              class="w-full"
              @change="handleTemplateChange"
            >
              <el-option v-for="t in templateList" :key="t.id" :label="t.name" :value="t.id" />
            </el-select>
            <div class="field-tip">
              只列出「启用中」的模板。模板里没标注字段时，合同正文将是一份空白模板。
            </div>
          </el-form-item>
          <el-form-item label="合同标题" required>
            <el-input v-model="title" maxlength="200" show-word-limit placeholder="例如：大锅小区 3-1801 施工合同" />
          </el-form-item>
        </el-form>
        <el-empty
          v-if="templateList.length === 0"
          :image-size="60"
          description="还没有启用的合同模板，请先到「电子合同 - 合同模板」上传并标注"
        />
      </div>

      <!-- 第二步：按模板字段填内容，客户 / 项目 / 金额自动预填 -->
      <div v-else-if="!result && step === 1">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="客户与项目信息已按项目自动填入，可直接修改；金额默认取该项目的方案成交价。"
          class="mb-12px"
        />
        <el-empty v-if="fields.length === 0" :image-size="60" description="该模板没有标注字段，可直接下一步" />
        <el-form v-else label-width="120px">
          <el-form-item v-for="field in fields" :key="field.key" :label="field.label">
            <el-input
              v-if="field.type === 'text'"
              v-model="values[field.key]"
              maxlength="200"
              :placeholder="`请输入${field.label}`"
            />
            <el-date-picker
              v-else-if="field.type === 'date'"
              v-model="values[field.key]"
              type="date"
              value-format="YYYY-MM-DD"
              :placeholder="`选择${field.label}`"
              class="w-full"
            />
            <el-input-number
              v-else
              v-model="values[field.key]"
              :precision="2"
              :controls="false"
              :min="0"
              placeholder="0.00"
              class="w-full"
            />
            <span class="field-page">第 {{ field.page }} 页</span>
          </el-form-item>
        </el-form>
      </div>

      <!-- 第三步：确认 -->
      <div v-else-if="!result && step === 2">
        <div class="confirm-row"><span class="confirm-label">项目</span>{{ project?.name }}</div>
        <div class="confirm-row"><span class="confirm-label">客户</span>{{ project?.customerName || '未关联客户' }}</div>
        <div class="confirm-row"><span class="confirm-label">合同标题</span>{{ title }}</div>
        <div class="confirm-row"><span class="confirm-label">方案金额</span>{{ planAmountText }}</div>
        <div class="confirm-row">
          <span class="confirm-label">填写项</span>
          <span>{{ filledCount }} 项</span>
        </div>
        <el-alert
          type="warning"
          :closable="false"
          show-icon
          title="签约后只会生成一份「合同草稿」，还需要到电子合同页生成 PDF 并完成盖章签署。"
          class="mt-12px"
        />
      </div>

      <!-- 结果页：告诉用户下一步去哪 -->
      <div v-else class="result-box">
        <el-result icon="success" title="合同已创建">
          <template #sub-title>
            <div class="result-no">合同编号：{{ result.contractNo }}</div>
            <div class="result-tip">请前往「电子合同」页生成 PDF 并完成签署，签完后回到项目页点「已签约」确认。</div>
          </template>
          <template #extra>
            <el-button type="primary" @click="goContract">前往电子合同</el-button>
            <el-button @click="visible = false">稍后处理</el-button>
          </template>
        </el-result>
      </div>
    </div>

    <template #footer>
      <template v-if="!result">
        <el-button @click="visible = false">取消</el-button>
        <el-button v-if="step > 0" @click="step--">上一步</el-button>
        <el-button v-if="step === 0" type="primary" :disabled="!templateId" @click="goNext">
          下一步
        </el-button>
        <el-button v-else-if="step === 1" type="primary" @click="step++">下一步</el-button>
        <el-button v-else type="primary" :loading="submitting" @click="submit">确认签约</el-button>
      </template>
      <el-button v-else type="primary" @click="visible = false">完成</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { TemplateFieldVO } from '@/api/saas/contract'
import { getProject } from '@/api/saas/project'
import { getPlan } from '@/api/saas/plan'
import { signProject, getSignTemplateList, type ProjectSignResult } from '@/api/saas/project/sign'
import { parseFields } from '@/views/saas/contract/shared'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SignContractDialog' })

const emit = defineEmits(['success'])
const message = useMessage()
const router = useRouter()

const visible = ref(false)
const step = ref(0)
const loading = ref(false)
const submitting = ref(false)
const project = ref<any>(null)
const templateList = ref<any[]>([])
const templateId = ref<number | undefined>(undefined)
const title = ref('')
const fields = ref<TemplateFieldVO[]>([])
const values = ref<Record<string, any>>({})
const planAmount = ref<number | undefined>(undefined)
const result = ref<ProjectSignResult | null>(null)

const planAmountText = computed(() =>
  planAmount.value ? `¥ ${Number(planAmount.value).toFixed(2)}` : '未关联方案 / 方案未定价'
)

const filledCount = computed(
  () => Object.values(values.value).filter((v) => v !== '' && v !== null && v !== undefined).length
)

/** 打开：拿到项目最新详情（列表行里没有地址 / 客户名） */
const open = async (row: any) => {
  visible.value = true
  step.value = 0
  result.value = null
  fields.value = []
  values.value = {}
  planAmount.value = undefined
  templateId.value = undefined
  project.value = row || null
  title.value = row?.name ? `${row.name} 施工合同` : ''

  loading.value = true
  try {
    if (row?.id) {
      const detail = await getProject(row.id)
      if (detail) project.value = { ...row, ...detail }
      if (project.value?.planId) {
        const plan = await getPlan(String(project.value.planId))
        planAmount.value = plan?.finalAmount != null ? Number(plan.finalAmount) : undefined
      }
    }
    if (templateList.value.length === 0) {
      templateList.value = await getSignTemplateList()
    }
  } finally {
    loading.value = false
  }
}

/** 换模板：直接用列表里带回来的字段定义，不再查一次模板详情 */
const handleTemplateChange = (id: number) => {
  fields.value = []
  values.value = {}
  const template = templateList.value.find((t) => t.id === id)
  fields.value = parseFields(template?.fields)
  const next: Record<string, any> = {}
  fields.value.forEach((field) => {
    next[field.key] = guessValue(field)
  })
  values.value = next
}

/**
 * 预填猜测
 *
 * 模板字段是各租户自己标的，key 不统一，所以按「类型 + 关键词」猜：
 * 金额 → 方案成交价；日期 → 今天；其余按甲方/地址/项目的关键词匹配。
 * 猜错也没关系 —— 三个字段全部可手改，预填只是省掉重复打字。
 */
const guessValue = (field: TemplateFieldVO) => {
  if (field.type === 'amount') return planAmount.value ?? undefined
  if (field.type === 'date') return formatDate(new Date(), 'YYYY-MM-DD')
  const hint = `${field.key} ${field.label}`.toLowerCase()
  if (/地址|address|addr/.test(hint)) return project.value?.address || ''
  if (/甲|party|客户|customer|buyer/.test(hint)) return project.value?.customerName || ''
  if (/项目|project/.test(hint)) return project.value?.name || ''
  return ''
}

const goNext = () => {
  if (!templateId.value) {
    message.warning('请先选择合同模板')
    return
  }
  step.value = 1
}

const submit = async () => {
  submitting.value = true
  try {
    result.value = await signProject({
      projectId: project.value.id,
      templateId: templateId.value!,
      title: title.value,
      fieldValues: values.value
    })
    emit('success')
  } finally {
    submitting.value = false
  }
}

const goContract = () => {
  visible.value = false
  router.push({ path: '/contract/list' })
}

const onClosed = () => {
  // 关掉即回到第一步：下次打开不该停在上一个项目的结果页
  step.value = 0
  result.value = null
  fields.value = []
  values.value = {}
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.sign-head {
  margin-bottom: 4px;
}

.sign-project {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.sign-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.sign-steps {
  margin: 16px 0 8px;
}

.sign-body {
  min-height: 180px;
}

.field-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.field-page {
  margin-left: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.confirm-row {
  display: flex;
  gap: 12px;
  padding: 12px 0;
  border-bottom: 1px solid var(--border-base, var(--color-palette-f0f1f6));
  font-size: 14px;
  color: var(--text-primary, var(--color-palette-17407f));

  &:last-child {
    border-bottom: none;
  }
}

.confirm-label {
  flex: 0 0 84px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.result-box {
  padding: 8px 0;
}

.result-no {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.result-tip {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
