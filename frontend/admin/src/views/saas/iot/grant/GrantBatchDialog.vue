<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="批量授权"
    width="720px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-steps :active="step" align-center finish-status="success" class="mb-16px">
      <el-step title="选实例范围" />
      <el-step title="选账号与级别" />
    </el-steps>

    <!-- ============ 第一步：范围 ============ -->
    <div v-show="step === 0" v-loading="instanceLoading">
      <el-radio-group v-model="scopeMode" class="mb-12px" @change="handleModeChange">
        <el-radio-button value="project">按项目批量</el-radio-button>
        <el-radio-button value="instance">手动选实例</el-radio-button>
      </el-radio-group>

      <el-form :inline="true" label-width="72px" class="-mb-10px">
        <el-form-item v-if="scopeMode === 'project'" label="项目">
          <el-select
            v-model="projectId"
            placeholder="选择项目，自动选中该项目下全部实例"
            filterable
            clearable
            class="!w-420px"
            @change="handleProjectChange"
          >
            <el-option v-for="p in projectOptions" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="筛选">
          <el-input
            v-model="keyword"
            placeholder="按实例名或项目名过滤"
            clearable
            class="!w-420px"
          />
        </el-form-item>
      </el-form>

      <div class="scope-box">
        <div class="scope-head">
          <el-checkbox
            :model-value="allChecked"
            :indeterminate="someChecked"
            @change="toggleAll"
          >
            全选
          </el-checkbox>
          <span class="scope-count">
            已选 <b>{{ selectedInstanceIds.length }}</b> 台 / 共 {{ visibleInstances.length }} 台
          </span>
        </div>
        <el-checkbox-group v-model="selectedInstanceIds" class="scope-body">
          <el-checkbox
            v-for="ins in visibleInstances"
            :key="ins.id"
            :value="ins.id"
            class="scope-item"
          >
            <span class="scope-name">{{ ins.name }}</span>
            <span class="scope-sub">{{ ins.projectName || '未归属项目' }}</span>
          </el-checkbox>
        </el-checkbox-group>
        <el-empty
          v-if="!visibleInstances.length"
          :description="
            scopeMode === 'project' && !projectId
              ? '先选一个项目，该项目下的实例会自动列出来并全选'
              : '没有可选实例，换个项目或清空筛选试试'
          "
          :image-size="60"
        />
      </div>
    </div>

    <!-- ============ 第二步：账号 + 级别 ============ -->
    <div v-show="step === 1">
      <el-alert
        class="mb-12px"
        type="info"
        :closable="false"
        show-icon
        :title="`将给 ${selectedInstanceIds.length} 台实例 × ${formData.userIds.length} 个账号写入授权`"
      />
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="92px">
        <el-form-item label="授权账号" prop="userIds">
          <el-select
            v-model="formData.userIds"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            placeholder="可多选账号"
            class="!w-full"
          >
            <el-option v-for="u in userOptions" :key="u.id" :label="userLabel(u)" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="权限级别" prop="grantLevel">
          <el-radio-group v-model="formData.grantLevel" class="level-group">
            <el-radio v-for="(v, k) in GRANT_LEVEL" :key="k" :value="Number(k)" class="level-radio">
              <span class="level-line">
                <el-tag :type="v.type" size="small" effect="light">{{ v.label }}</el-tag>
                <span class="level-desc">{{ v.desc }}</span>
              </span>
            </el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="到期时间">
          <el-date-picker
            v-model="formData.expireTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="不填表示长期有效"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="formData.remark"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-word-limit
            placeholder="选填：这批授权是干什么用的"
          />
        </el-form-item>
      </el-form>
    </div>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button v-if="step === 1" @click="step = 0">上一步</el-button>
      <el-button v-if="step === 0" type="primary" @click="goNext">下一步</el-button>
      <el-button v-else type="primary" :loading="submitting" @click="submitForm">
        提交授权
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import {
  GRANT_LEVEL,
  batchGrant,
  type GrantBatchReq
} from '@/api/saas/iot/grant'
import { getInstanceSimpleList, type HaInstanceVO } from '@/api/saas/iot/instance'
import { getProjectPage } from '@/api/saas/project'
import { getSimpleUserList } from '@/api/system/user'

defineOptions({ name: 'SaasIotGrantBatchDialog' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const step = ref(0)
const submitting = ref(false)
const instanceLoading = ref(false)
const formRef = ref()

const scopeMode = ref<'project' | 'instance'>('project')
const projectId = ref<number>()
const keyword = ref('')

const instanceOptions = ref<HaInstanceVO[]>([])
const projectOptions = ref<any[]>([])
const userOptions = ref<any[]>([])

const selectedInstanceIds = ref<number[]>([])

const formData = ref<GrantBatchReq>({
  userIds: [],
  grantLevel: 1,
  expireTime: undefined,
  remark: ''
})

const rules = reactive({
  userIds: [{ required: true, message: '请至少选择一个账号', trigger: 'change' }],
  grantLevel: [{ required: true, message: '请选择权限级别', trigger: 'change' }]
})

const userLabel = (u: any) => (u.nickname ? `${u.nickname}（${u.username}）` : u.username)

/**
 * 项目模式下只显示该项目下的实例（选中项在切项目时整体替换）；
 * 手动模式显示全部，关键词只作用于显示，不动已选中的 id。
 * 项目模式没选项目时返回空，逼用户先明确一个项目 —— 否则「全选」会把全公司的实例都授出去。
 */
const visibleInstances = computed(() => {
  if (scopeMode.value === 'project' && !projectId.value) return []
  const kw = keyword.value.trim().toLowerCase()
  return instanceOptions.value.filter((ins) => {
    if (scopeMode.value === 'project' && ins.projectId !== projectId.value) {
      return false
    }
    if (!kw) return true
    return (
      (ins.name || '').toLowerCase().includes(kw) ||
      (ins.projectName || '').toLowerCase().includes(kw)
    )
  })
})

const allChecked = computed(
  () =>
    visibleInstances.value.length > 0 &&
    visibleInstances.value.every((ins) => selectedInstanceIds.value.includes(ins.id!))
)

const someChecked = computed(
  () =>
    !allChecked.value &&
    visibleInstances.value.some((ins) => selectedInstanceIds.value.includes(ins.id!))
)

const toggleAll = (checked: boolean) => {
  const visibleIds = visibleInstances.value.map((ins) => ins.id!)
  if (checked) {
    // 保留其他项目已选的，避免切来切去丢选择
    selectedInstanceIds.value = [...new Set([...selectedInstanceIds.value, ...visibleIds])]
  } else {
    selectedInstanceIds.value = selectedInstanceIds.value.filter((id) => !visibleIds.includes(id))
  }
}

const handleProjectChange = () => {
  // 按项目批量时默认全选，用户再逐个去掉
  selectedInstanceIds.value = visibleInstances.value.map((ins) => ins.id!)
}

const handleModeChange = () => {
  // 切模式时清空，避免把上一个模式的选择带过去
  selectedInstanceIds.value = []
  keyword.value = ''
}

const loadOptions = async () => {
  instanceLoading.value = true
  try {
    const [instances, projects, users] = await Promise.all([
      getInstanceSimpleList().catch(() => []),
      getProjectPage({ pageNo: 1, pageSize: 100 }).catch(() => ({ list: [] })),
      getSimpleUserList().catch(() => [])
    ])
    instanceOptions.value = instances || []
    projectOptions.value = projects?.list || []
    userOptions.value = users || []
  } finally {
    instanceLoading.value = false
  }
}

const open = () => {
  dialogVisible.value = true
  step.value = 0
  scopeMode.value = 'project'
  projectId.value = undefined
  keyword.value = ''
  selectedInstanceIds.value = []
  formData.value = { userIds: [], grantLevel: 1, expireTime: undefined, remark: '' }
  formRef.value?.clearValidate()
}
defineExpose({ open })

const goNext = () => {
  if (!selectedInstanceIds.value.length) {
    message.warning('请至少勾选一台实例')
    return
  }
  step.value = 1
}

const submitForm = async () => {
  if (!formRef.value) return
  const valid = await formRef.value.validate()
  if (!valid) return

  submitting.value = true
  try {
    const count = await batchGrant({
      instanceIds: selectedInstanceIds.value,
      userIds: formData.value.userIds,
      grantLevel: formData.value.grantLevel,
      expireTime: formData.value.expireTime || undefined,
      remark: formData.value.remark?.trim() || undefined
    })
    // 条数是后端实际写入的数量（已存在的按更新处理），和前端勾选数量可能不同
    message.success(`成功授权 ${count ?? 0} 条`)
    dialogVisible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}

onMounted(loadOptions)
</script>

<style lang="scss" scoped>
.mb-10px {
  margin-bottom: 12px;
}

.mb-16px {
  margin-bottom: 16px;
}

.scope-box {
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  overflow: hidden;
}

.scope-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  background: var(--el-fill-color-light, var(--color-palette-f5f7fa));
}

.scope-count {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.scope-body {
  display: flex;
  flex-direction: column;
  max-height: 280px;
  overflow: auto;
  padding: 8px 12px;
}

.scope-item {
  height: auto;
  padding: 8px 0;
  margin-right: 0;
}

.scope-name {
  color: var(--text-primary, var(--color-palette-17407f));
}

.scope-sub {
  margin-left: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.level-group {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
}

.level-radio {
  height: auto;
  margin-right: 0;
}

.level-line {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.level-desc {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
