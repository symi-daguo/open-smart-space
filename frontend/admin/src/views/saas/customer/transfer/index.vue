<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="transfer-page">
    <ContentWrap>
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="离职转移会批量改动归属关系，请先确认预览数量"
        description="转移后原业务员名下的客户与项目会全部改到接手人名下，操作不可撤销。建议先把原账号停用，再执行转移。"
      />
    </ContentWrap>

    <ContentWrap>
      <el-form :model="form" label-width="110px" class="transfer-form">
        <el-form-item label="原业务员（离职）" required>
          <el-select
            v-model="form.fromUserId"
            placeholder="选择离职的业务员"
            filterable
            clearable
            class="!w-320px"
            @change="refreshPreview"
          >
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :label="userLabel(u)"
              :value="u.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="接手人" required>
          <el-select
            v-model="form.toUserId"
            placeholder="选择接手的业务员"
            filterable
            clearable
            class="!w-320px"
            @change="refreshPreview"
          >
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :label="userLabel(u)"
              :value="u.id"
              :disabled="u.id === form.fromUserId"
            />
          </el-select>
          <div v-if="sameUser" class="form-tip is-error">原业务员和接手人不能是同一个人</div>
        </el-form-item>

        <el-form-item label="转移范围">
          <el-checkbox v-model="form.transferCustomer" @change="refreshPreview">客户</el-checkbox>
          <el-checkbox v-model="form.transferProject" @change="refreshPreview">项目</el-checkbox>
        </el-form-item>

        <!-- 预览：确认前的最后一道闸，数字不对就不要点确认 -->
        <el-form-item label="将要转移">
          <div class="preview-row" v-loading="previewing">
            <div class="preview-item">
              <span class="preview-num">{{ preview.customerCount ?? 0 }}</span>
              <span class="preview-label">个客户</span>
            </div>
            <div class="preview-item">
              <span class="preview-num">{{ preview.projectCount ?? 0 }}</span>
              <span class="preview-label">个项目</span>
            </div>
            <div class="preview-item">
              <span class="preview-num">{{ preview.taskCount ?? 0 }}</span>
              <span class="preview-label">条施工任务</span>
            </div>
            <span class="preview-hint">{{ previewHint }}</span>
          </div>
        </el-form-item>

        <el-form-item>
          <el-button
            type="primary"
            :loading="submitting"
            :disabled="!canSubmit"
            @click="handleSubmit"
            v-hasPermi="['saas:customer:transfer']"
          >
            <Icon icon="ep:switch" class="mr-5px" /> 确认转移
          </el-button>
          <el-button @click="resetForm">重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { getSimpleUserList } from '@/api/system/user'
import {
  getTransferPreview,
  transferCustomers,
  type CustomerTransferResultVO
} from '@/api/saas/customer'

defineOptions({ name: 'SaasCustomerTransfer' })

const message = useMessage()

const userOptions = ref<any[]>([])
const previewing = ref(false)
const submitting = ref(false)
const preview = ref<CustomerTransferResultVO>({ customerCount: 0, projectCount: 0, taskCount: 0 })

const form = reactive({
  fromUserId: undefined as number | undefined,
  toUserId: undefined as number | undefined,
  transferCustomer: true,
  transferProject: true
})

const sameUser = computed(
  () => !!form.fromUserId && !!form.toUserId && form.fromUserId === form.toUserId
)

const canSubmit = computed(() => {
  if (!form.fromUserId || !form.toUserId || sameUser.value) return false
  if (!form.transferCustomer && !form.transferProject) return false
  // 三个数都是 0 时没必要让用户点确认（点下去也只是空跑一次事务）。
  // 任务也要算：他可能是别人项目里的施工负责人，名下没客户没项目但有 40 条任务。
  return (
    (preview.value.customerCount ?? 0) > 0 ||
    (preview.value.projectCount ?? 0) > 0 ||
    (preview.value.taskCount ?? 0) > 0
  )
})

const previewHint = computed(() => {
  if (!form.fromUserId) return '先选择原业务员'
  if (!form.toUserId) return '选好接手人后显示转移数量'
  if (sameUser.value) return '原业务员与接手人相同'
  if (!form.transferCustomer && !form.transferProject) return '至少勾选「客户」或「项目」'
  return '（客户按归属人统计；项目含他当项目经理的 + 他名下客户尚未指定经理的；任务按施工负责人统计）'
})

const userLabel = (u: any) => (u.nickname ? `${u.nickname}（${u.username}）` : u.username)

/**
 * 刷新预览
 *
 * 两个人都必须选好才发请求：后端会校验「原业务员 ≠ 接手人」，
 * 提前用占位值填 toUserId 只会把「不能同一人」当成错误吞掉，预览永远显示 0。
 */
const refreshPreview = async () => {
  if (!form.fromUserId || !form.toUserId) {
    preview.value = { customerCount: 0, projectCount: 0, taskCount: 0 }
    return
  }
  previewing.value = true
  try {
    preview.value =
      (await getTransferPreview({
        fromUserId: form.fromUserId,
        toUserId: form.toUserId,
        transferCustomer: form.transferCustomer,
        transferProject: form.transferProject
      }).catch(() => ({ customerCount: 0, projectCount: 0, taskCount: 0 }))) || {
        customerCount: 0,
        projectCount: 0,
        taskCount: 0
      }
  } finally {
    previewing.value = false
  }
}

const handleSubmit = async () => {
  const fromName = userOptions.value.find((u) => u.id === form.fromUserId)?.nickname || form.fromUserId
  const toName = userOptions.value.find((u) => u.id === form.toUserId)?.nickname || form.toUserId
  await message.confirm(
    `确定把「${fromName}」名下的 ${preview.value.customerCount} 个客户、` +
      `${preview.value.projectCount} 个项目、${preview.value.taskCount} 条施工任务转给「${toName}」吗？` +
      `该操作不可撤销。`
  )
  submitting.value = true
  try {
    const result = await transferCustomers({ ...form })
    message.success(
      `转移完成：客户 ${result?.customerCount ?? 0} 个、项目 ${result?.projectCount ?? 0} 个、` +
        `施工任务 ${result?.taskCount ?? 0} 条`
    )
    resetForm()
  } finally {
    submitting.value = false
  }
}

const resetForm = () => {
  form.fromUserId = undefined
  form.toUserId = undefined
  form.transferCustomer = true
  form.transferProject = true
  preview.value = { customerCount: 0, projectCount: 0, taskCount: 0 }
}

onMounted(async () => {
  userOptions.value = (await getSimpleUserList().catch(() => [])) || []
})
</script>

<style lang="scss" scoped>
.transfer-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.transfer-form {
  padding-top: 8px;
}

.form-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-left: 8px;

  &.is-error {
    color: var(--color-palette-f56c6c);
  }
}

.preview-row {
  display: flex;
  align-items: baseline;
  gap: 16px;
  flex-wrap: wrap;
}

.preview-item {
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.preview-num {
  font-size: 24px;
  font-weight: 600;
  color: var(--accent-text);
  font-variant-numeric: tabular-nums;
}

.preview-label {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.preview-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
