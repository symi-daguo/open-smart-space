<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formData.id ? '编辑 frp 服务端' : '新增 frp 服务端'"
    width="680px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="120px" v-loading="formLoading">
      <el-form-item label="服务端名称" prop="name">
        <el-input v-model="formData.name" placeholder="例如：示例 frps" maxlength="64" show-word-limit />
      </el-form-item>

      <el-form-item label="服务端地址" prop="serverAddr">
        <el-input v-model="formData.serverAddr" placeholder="frp.example.com 或 39.1.2.3" maxlength="128" />
        <div class="form-hint">
          客户端要连的公网 IP 或域名，<b>不要带 http://</b>；带了我们也会自动去掉
        </div>
      </el-form-item>

      <el-form-item label="bind_port" prop="serverPort">
        <el-input-number v-model="formData.serverPort" :min="1" :max="65535" controls-position="right" />
        <span class="form-hint inline">frps.ini 里的 bind_port，默认 7000</span>
      </el-form-item>

      <el-form-item label="dashboard 端口" prop="dashboardPort">
        <el-input-number v-model="formData.dashboardPort" :min="1" :max="65535" controls-position="right" />
        <span class="form-hint inline">选填，填了才能去 frps 面板人工看隧道</span>
      </el-form-item>

      <el-form-item label="认证 token" prop="authToken">
        <el-input
          v-model="formData.authToken"
          type="password"
          show-password
          :placeholder="tokenPlaceholder"
          maxlength="128"
        />
        <div class="form-hint">{{ tokenHint }}</div>
      </el-form-item>

      <el-form-item label="vhost 端口" prop="vhostHttpPort">
        <el-input-number v-model="formData.vhostHttpPort" :min="1" :max="65535" controls-position="right" />
        <span class="form-hint inline">选填，本项目走 tcp 模式，一般留空</span>
      </el-form-item>

      <el-form-item label="端口池区间" prop="remotePortStart">
        <div class="range-row">
          <el-input-number v-model="formData.remotePortStart" :min="1024" :max="65535" controls-position="right" />
          <span class="range-sep">~</span>
          <el-input-number v-model="formData.remotePortEnd" :min="1024" :max="65535" controls-position="right" />
          <span class="form-hint inline">容量 {{ capacity }} 个</span>
        </div>
        <div class="form-hint">
          给每台 HA 分配一个远程端口，从区间里取第一个空闲的。至少 10 个，建议 20000-20999
        </div>
      </el-form-item>

      <el-form-item label="状态" prop="status">
        <el-radio-group v-model="formData.status">
          <el-radio :value="1">启用</el-radio>
          <el-radio :value="0">停用</el-radio>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="2"
          maxlength="256"
          show-word-limit
          placeholder="选填：机房位置、带宽、负责人"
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
  getFrpServer,
  createFrpServer,
  updateFrpServer,
  type FrpServerVO
} from '@/api/saas/iot/frp'

defineOptions({ name: 'SaasIotFrpServerForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formRef = ref()

const emptyForm = (): FrpServerVO => ({
  id: undefined,
  name: '',
  serverAddr: '',
  serverPort: 7000,
  dashboardPort: undefined,
  authToken: '',
  vhostHttpPort: undefined,
  remotePortStart: 20000,
  remotePortEnd: 20999,
  status: 1,
  remark: ''
})

const formData = ref<FrpServerVO>(emptyForm())

/** 端口池容量，实时给用户看「这点区间够装几台」 */
const capacity = computed(() => {
  const start = formData.value.remotePortStart || 0
  const end = formData.value.remotePortEnd || 0
  return end > start ? end - start + 1 : 0
})

/** 编辑时输入框留空：详情回的是掩码 abcd12***wxyz，回填后直接保存会把真 token 冲掉 */
const tokenPlaceholder = computed(() =>
  formData.value.id ? '留空表示不修改当前 token' : 'frps 的 auth.token，没配可留空'
)

const tokenHint = computed(() =>
  formData.value.id
    ? '只有填新值才会改 token；生成客户端配置时用的是库里的真 token'
    : '接口只回掩码；生成客户端配置时才会把明文写进配置文本'
)

const rules = reactive({
  name: [{ required: true, message: '服务端名称不能为空', trigger: 'blur' }],
  serverAddr: [
    { required: true, message: '服务端地址不能为空', trigger: 'blur' },
    {
      pattern: /^[a-zA-Z0-9.-]+(:\d+)?$/,
      message: '填域名或 IP（可带端口），不要带 http:// 或斜杠',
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
    const detail = await getFrpServer(id)
    formData.value = {
      id: detail.id,
      name: detail.name,
      serverAddr: detail.serverAddr,
      serverPort: detail.serverPort ?? 7000,
      dashboardPort: detail.dashboardPort ?? undefined,
      // token 不回填，见 tokenPlaceholder
      authToken: '',
      vhostHttpPort: detail.vhostHttpPort ?? undefined,
      remotePortStart: detail.remotePortStart ?? 20000,
      remotePortEnd: detail.remotePortEnd ?? 20999,
      status: detail.status ?? 1,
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
  if (capacity.value > 0 && capacity.value < 10) {
    message.warning('端口池至少留 10 个端口，否则装到第二台 HA 就用尽了')
    return
  }

  formLoading.value = true
  try {
    // 空串统一转 undefined：后端把「没传」当成「不修改」，
    // 如果提交 ""，会走到 blankToNull 一样的效果，但语义上别依赖它
    const payload: FrpServerVO = {
      ...formData.value,
      dashboardPort: formData.value.dashboardPort || undefined,
      vhostHttpPort: formData.value.vhostHttpPort || undefined,
      authToken: formData.value.authToken?.trim() || undefined
    }
    if (formData.value.id) {
      await updateFrpServer(payload)
      message.success('服务端已更新')
    } else {
      await createFrpServer(payload)
      message.success('服务端已创建，可以给 HA 实例启用隧道了')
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

  &.inline {
    margin-top: 0;
    margin-left: 12px;
  }

  b {
    color: var(--text-primary, var(--color-palette-17407f));
  }
}

.range-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.range-sep {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
