<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="编辑设备"
    width="720px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="104px" v-loading="formLoading">
      <!-- HA 侧字段只读：这几个是 HA 说了算的，本地改了下一轮同步就被刷回去 -->
      <div class="section-title">
        <span class="bar"></span>HA 侧信息
        <span class="title-hint">以下字段由 Home Assistant 维护，本地只能看不能改</span>
      </div>
      <el-descriptions :column="2" border size="small" class="readonly-block">
        <el-descriptions-item label="实体 ID">
          <span class="mono">{{ formData.entityId || '—' }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="所属实例">
          {{ formData.instanceName || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="类型">
          {{ domainLabel(formData.domain) }}
        </el-descriptions-item>
        <el-descriptions-item label="当前状态">
          <el-tag :type="stateTagType(formData.state)" effect="light" round size="small">
            {{ formData.state || '未知' }}
          </el-tag>
          <el-tag v-if="formData.available === false" type="danger" effect="plain" size="small" class="ml-6px">
            离线
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="实体类别">
          {{ formData.deviceClass || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="最后同步">
          {{ formData.lastSynced ? formatDate(formData.lastSynced, 'YYYY-MM-DD HH:mm') : '从未同步' }}
        </el-descriptions-item>
      </el-descriptions>

      <!-- 本地维护字段：同步不会覆盖这几项 -->
      <div class="section-title">
        <span class="bar"></span>本地维护
        <span class="title-hint">这几项只存在本地，同步设备时不会被 HA 的数据覆盖</span>
      </div>
      <el-row :gutter="20">
        <el-col :span="12">
          <el-form-item label="显示名" prop="friendlyName">
            <el-input
              v-model="formData.friendlyName"
              placeholder="客户看得懂的名字，如「客厅主灯」"
              maxlength="128"
              show-word-limit
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="房间" prop="roomName">
            <el-input
              v-model="formData.roomName"
              placeholder="方案里的房间名，如「主卧」"
              maxlength="64"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="关联产品" prop="productId">
            <el-select
              v-model="formData.productId"
              filterable
              clearable
              placeholder="这台设备是方案里的哪个产品"
              class="w-full"
            >
              <el-option
                v-for="p in productList"
                :key="p.id"
                :label="p.name + (p.model ? ' · ' + p.model : '')"
                :value="p.id"
              />
              <!-- 没有产品库查询权限时下拉是空的：用详情里带回的 productName 兜一个，避免直接显示一串数字 ID -->
              <el-option
                v-if="formData.productId && productList.length === 0 && formData.productName"
                :label="formData.productName"
                :value="formData.productId"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="关联项目" prop="projectId">
            <el-select
              v-model="formData.projectId"
              filterable
              clearable
              placeholder="装在哪一个项目里"
              class="w-full"
            >
              <el-option v-for="prj in projectList" :key="prj.id" :label="prj.name" :value="prj.id" />
              <!-- 没有项目库查询权限时同理：用详情带回的 projectName 兜住，别露出裸 ID -->
              <el-option
                v-if="formData.projectId && projectList.length === 0 && formData.projectName"
                :label="formData.projectName"
                :value="formData.projectId"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="备注" prop="remark">
            <el-input
              v-model="formData.remark"
              type="textarea"
              :rows="2"
              maxlength="512"
              show-word-limit
              placeholder="例如：装在玄关吊顶，走 2 路零火线"
            />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitLoading" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { getDevice, updateDevice, domainLabel, stateTagType } from '@/api/saas/iot/device'
import { getProductSimpleList } from '@/api/saas/product'
import { getProjectPage } from '@/api/saas/project'
import { hasPermission } from '@/directives/permission/hasPermi'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'DeviceEditForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const submitLoading = ref(false)
const formRef = ref()

const productList = ref<any[]>([])
const projectList = ref<any[]>([])
/** 下拉数据只加载一次，弹窗反复开关不用重复请求 */
const optionsLoaded = ref(false)

const emptyForm = () => ({
  id: undefined,
  instanceId: undefined,
  instanceName: '',
  entityId: '',
  domain: '',
  deviceClass: '',
  state: '',
  available: true,
  lastSynced: '',
  friendlyName: '',
  productId: undefined,
  /** 联表带回的产品名，用于「没有产品库权限」时兜住下拉显示 */
  productName: '',
  projectId: undefined,
  /** 联表带回的项目名，同上，用于无项目库权限时兜住下拉显示 */
  projectName: '',
  roomName: '',
  remark: ''
})

const formData = ref<any>(emptyForm())

// 只有显示名有校验：另外 4 个字段清空是合法操作（等于解绑）
const rules = reactive({
  friendlyName: [{ max: 128, message: '显示名不能超过 128 字', trigger: 'blur' }],
  roomName: [{ max: 64, message: '房间名不能超过 64 字', trigger: 'blur' }]
})

const loadOptions = async () => {
  if (optionsLoaded.value) return
  // 产品/项目下拉各自有权限点。没权限就不发请求：
  // axios 层对 403 会先弹一条「没有该操作权限」的红条再 reject，catch 拦不住那条提示，
  // 而这两个下拉对「改显示名/房间/备注」并不是必需的，降级成空列表即可。
  const tasks: Promise<any>[] = []
  if (hasPermission(['saas:product:query'])) {
    tasks.push(
      getProductSimpleList()
        .then((d) => (productList.value = d || []))
        .catch(() => (productList.value = []))
    )
  }
  if (hasPermission(['saas:project:query'])) {
    tasks.push(
      getProjectPage({ pageNo: 1, pageSize: 200 })
        .then((d) => (projectList.value = d?.list || []))
        .catch(() => (projectList.value = []))
    )
  }
  await Promise.all(tasks)
  optionsLoaded.value = true
}

const open = async (id: number) => {
  dialogVisible.value = true
  formLoading.value = true
  formData.value = emptyForm()
  formRef.value?.resetFields()
  try {
    await loadOptions()
    const data = await getDevice(id)
    formData.value = {
      ...emptyForm(),
      ...data
    }
  } finally {
    formLoading.value = false
  }
}

const handleSubmit = async () => {
  if (!formRef.value) return
  await formRef.value.validate()
  submitLoading.value = true
  try {
    // 只提交这 5 个字段，实体 ID / 实例 / 状态一律不回传 —— 后端也不收
    await updateDevice({
      id: formData.value.id,
      friendlyName: formData.value.friendlyName,
      productId: formData.value.productId,
      projectId: formData.value.projectId,
      roomName: formData.value.roomName,
      remark: formData.value.remark
    })
    message.success('保存成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    submitLoading.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.section-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin: 4px 0 12px;

  .bar {
    width: 3px;
    height: 14px;
    border-radius: 4px;
    background: var(--el-color-primary, var(--color-palette-2157ac));
  }

  .title-hint {
    font-weight: 400;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    font-size: 12px;
  }
}

.readonly-block {
  margin-bottom: 24px;

  :deep(.el-descriptions__label) {
    width: 88px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
}
</style>
