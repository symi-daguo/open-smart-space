<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formData.id ? '编辑 HA 实例' : '新增 HA 实例'"
    width="640px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="104px" v-loading="formLoading">
      <el-form-item label="实例名称" prop="name">
        <el-input v-model="formData.name" placeholder="例如：总部 HA" maxlength="64" show-word-limit />
      </el-form-item>
      <el-form-item label="HA 地址" prop="baseUrl">
        <el-input v-model="formData.baseUrl" placeholder="http://127.0.0.1:8123" maxlength="256" />
        <div class="form-hint">含协议和端口，不要带结尾斜杠；内网地址填 IP 即可</div>
      </el-form-item>
      <el-form-item label="访问令牌" prop="accessToken">
        <el-input
          v-model="formData.accessToken"
          type="password"
          show-password
          :placeholder="tokenPlaceholder"
          maxlength="512"
        />
        <div class="form-hint">{{ tokenHint }}</div>
      </el-form-item>
      <el-form-item label="部署位置" prop="location">
        <el-input v-model="formData.location" placeholder="例如：演示机房" maxlength="128" />
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="2"
          maxlength="512"
          show-word-limit
          placeholder="选填：负责人、维护窗口等"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, computed } from 'vue'
import {
  getInstance,
  createInstance,
  updateInstance,
  updateInstanceToken,
  type HaInstanceVO
} from '@/api/saas/iot/instance'

defineOptions({ name: 'SaasIotInstanceForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formRef = ref()

const emptyForm = (): HaInstanceVO => ({
  id: undefined,
  name: '',
  baseUrl: '',
  accessToken: '',
  location: '',
  remark: ''
})

const formData = ref<HaInstanceVO>(emptyForm())

/**
 * 编辑时输入框永远留空
 *
 * 详情接口给回来的是掩码（eyJhbG***ab12），不能回填到输入框 ——
 * 用户不改令牌直接保存，掩码就会被当成新令牌写进库。
 */
const tokenPlaceholder = computed(() =>
  formData.value.id ? '留空表示不修改当前令牌' : 'HA 长期访问令牌，可稍后再配'
)

const tokenHint = computed(() =>
  formData.value.id
    ? '只有在这里输入新值才会改令牌；填了就会覆盖原令牌'
    : 'HA 里「个人资料 → 安全 → 长期访问令牌」创建，保存后接口只回掩码'
)

const rules = reactive({
  name: [{ required: true, message: '实例名称不能为空', trigger: 'blur' }],
  baseUrl: [
    { required: true, message: 'HA 地址不能为空', trigger: 'blur' },
    {
      pattern: /^https?:\/\/.+/,
      message: '需要以 http:// 或 https:// 开头，例如 http://127.0.0.1:8123',
      trigger: 'blur'
    }
  ]
})

const open = async (id?: number) => {
  dialogVisible.value = true
  formData.value = emptyForm()
  formRef.value?.clearValidate()
  if (!id) return

  formLoading.value = true
  try {
    const detail = await getInstance(id)
    formData.value = {
      id: detail.id,
      name: detail.name,
      baseUrl: detail.baseUrl,
      // 令牌不回填，见 tokenPlaceholder 的注释
      accessToken: '',
      location: detail.location,
      remark: detail.remark
    }
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })

const submitForm = async () => {
  if (!formRef.value) return
  const valid = await formRef.value.validate()
  if (!valid) return

  formLoading.value = true
  try {
    const token = formData.value.accessToken?.trim()
    if (formData.value.id) {
      // 普通字段走 update：后端会忽略 accessToken，不会拿掩码冲掉真令牌
      await updateInstance({
        id: formData.value.id,
        name: formData.value.name,
        baseUrl: formData.value.baseUrl,
        location: formData.value.location,
        remark: formData.value.remark
      })
      if (token) {
        await updateInstanceToken(formData.value.id, token)
      }
      message.success(token ? '实例已更新，令牌已重置' : '实例已更新')
    } else {
      await createInstance({
        name: formData.value.name,
        baseUrl: formData.value.baseUrl,
        accessToken: token || undefined,
        location: formData.value.location,
        remark: formData.value.remark
      })
      message.success('实例已创建，建议点「测试连接」确认可达')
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
</style>
