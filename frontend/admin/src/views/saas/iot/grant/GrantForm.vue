<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="isEdit ? '编辑授权' : '新增授权'"
    width="600px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-alert
      v-if="isEdit"
      class="mb-12px"
      type="info"
      :closable="false"
      show-icon
      title="只能改级别、到期时间和备注"
      description="要换实例或换账号，请删掉这条授权重新建一条，避免留下两条互相打架的记录。"
    />

    <el-form
      ref="formRef"
      v-loading="formLoading"
      :model="formData"
      :rules="rules"
      label-width="92px"
    >
      <el-form-item v-if="!isEdit" label="HA 实例" prop="instanceId">
        <el-select
          v-model="formData.instanceId"
          placeholder="选择要授权的 HA 实例"
          filterable
          class="!w-full"
        >
          <el-option
            v-for="ins in instanceOptions"
            :key="ins.id"
            :label="ins.name"
            :value="ins.id"
          >
            <span>{{ ins.name }}</span>
            <span class="option-sub">{{ ins.projectName || '未归属项目' }}</span>
          </el-option>
        </el-select>
      </el-form-item>
      <el-form-item v-else label="HA 实例">
        <div class="readonly-box">
          <span class="readonly-main">{{ current?.instanceName || '实例 #' + current?.instanceId }}</span>
          <span class="readonly-sub">{{ current?.projectName || '未归属项目' }}</span>
        </div>
      </el-form-item>

      <el-form-item v-if="!isEdit" label="授权账号" prop="userId">
        <el-select
          v-model="formData.userId"
          placeholder="选择要授权的账号"
          filterable
          class="!w-full"
        >
          <el-option
            v-for="u in userOptions"
            :key="u.id"
            :label="userLabel(u)"
            :value="u.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-else label="授权账号">
        <div class="readonly-box">
          <span class="readonly-main">{{ current?.userNickname || current?.userName }}</span>
          <span class="readonly-sub">{{ current?.userName }}</span>
        </div>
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

      <el-form-item label="到期时间" prop="expireTime">
        <el-date-picker
          v-model="formData.expireTime"
          type="datetime"
          value-format="YYYY-MM-DD HH:mm:ss"
          placeholder="不填表示长期有效"
          class="!w-full"
        />
        <div class="form-hint">到期后该账号自动失去权限，记录保留并标记「已过期」</div>
      </el-form-item>

      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="2"
          maxlength="255"
          show-word-limit
          placeholder="选填：为什么给这个权限，例如「现场负责人」"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, nextTick } from 'vue'
import {
  GRANT_LEVEL,
  createGrant,
  updateGrant,
  type GrantVO,
  type GrantSaveReq
} from '@/api/saas/iot/grant'
import { getInstanceSimpleList, type HaInstanceVO } from '@/api/saas/iot/instance'
import { getSimpleUserList } from '@/api/system/user'

defineOptions({ name: 'SaasIotGrantForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formRef = ref()
const current = ref<GrantVO>()

const instanceOptions = ref<HaInstanceVO[]>([])
const userOptions = ref<any[]>([])

const emptyForm = (): GrantSaveReq => ({
  instanceId: undefined,
  userId: undefined,
  // 默认给「查看」：最小权限起步，需要再加
  grantLevel: 1,
  expireTime: undefined,
  remark: ''
})

const formData = ref<GrantSaveReq>(emptyForm())

const isEdit = computed(() => !!formData.value.id)

const rules = reactive({
  instanceId: [{ required: true, message: '请选择 HA 实例', trigger: 'change' }],
  userId: [{ required: true, message: '请选择授权账号', trigger: 'change' }],
  grantLevel: [{ required: true, message: '请选择权限级别', trigger: 'change' }]
})

const userLabel = (u: any) => (u.nickname ? `${u.nickname}（${u.username}）` : u.username)

const loadOptions = async () => {
  const [instances, users] = await Promise.all([
    getInstanceSimpleList().catch(() => []),
    getSimpleUserList().catch(() => [])
  ])
  instanceOptions.value = instances || []
  userOptions.value = users || []
}
onMounted(loadOptions)

/** 传 row 是编辑，不传是新增 */
const open = (row?: GrantVO) => {
  dialogVisible.value = true
  current.value = row
  formData.value = row
    ? {
        id: row.id,
        instanceId: row.instanceId,
        userId: row.userId,
        grantLevel: row.grantLevel ?? 1,
        expireTime: row.expireTime,
        remark: row.remark || ''
      }
    : emptyForm()
  // 弹窗是懒渲染的，等表单挂上再清校验红字
  nextTick(() => formRef.value?.clearValidate())
}
defineExpose({ open })

const submitForm = async () => {
  if (!formRef.value) return
  const valid = await formRef.value.validate()
  if (!valid) return

  // 空字符串会被后端当天解析，统一转成 undefined 表示「长期」
  const payload: GrantSaveReq = {
    ...formData.value,
    expireTime: formData.value.expireTime || undefined,
    remark: formData.value.remark?.trim() || undefined
  }

  formLoading.value = true
  try {
    if (payload.id) {
      await updateGrant({
        id: payload.id,
        grantLevel: payload.grantLevel,
        expireTime: payload.expireTime,
        remark: payload.remark
      })
      message.success('授权已更新')
    } else {
      await createGrant(payload)
      message.success('授权已创建')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
</script>

<style lang="scss" scoped>
.form-hint {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.readonly-box {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}

.readonly-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.readonly-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

/* 三个级别各占一行，说明文字才不会挤在一起 */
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

.option-sub {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
