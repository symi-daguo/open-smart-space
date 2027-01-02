<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="ruleId ? '编辑告警规则' : '新建告警规则'"
    width="620px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" v-loading="loading" :model="form" :rules="rules" label-width="92px">
      <el-form-item label="规则名称" prop="name">
        <el-input v-model="form.name" maxlength="64" show-word-limit placeholder="例如：客厅温度过高" />
      </el-form-item>

      <el-form-item label="规则类型" prop="type">
        <el-radio-group v-model="form.type" @change="handleTypeChange">
          <el-radio v-for="(v, k) in ALERT_TYPE" :key="k" :value="Number(k)">{{ v.label }}</el-radio>
        </el-radio-group>
        <div class="form-tip">{{ ALERT_TYPE[form.type]?.desc }}</div>
      </el-form-item>

      <!-- type=1 选实例；type=2/3 选设备。留空都表示「全部」 -->
      <el-form-item :label="form.type === 1 ? '监控实例' : '监控设备'">
        <el-select
          v-if="form.type === 1"
          v-model="form.targetId"
          placeholder="留空表示全部实例"
          clearable
          class="!w-full"
        >
          <el-option
            v-for="item in instanceOptions"
            :key="item.id"
            :label="`${item.name}（${item.baseUrl || '未填地址'}）`"
            :value="item.id"
          />
        </el-select>
        <el-select
          v-else
          v-model="form.targetId"
          placeholder="输入设备名搜索，留空表示全部设备"
          clearable
          filterable
          remote
          :remote-method="searchDevices"
          :loading="deviceLoading"
          class="!w-full"
        >
          <el-option
            v-for="item in deviceOptions"
            :key="item.id"
            :label="`${item.friendlyName || item.entityId}（${item.domain}）`"
            :value="item.id"
          />
        </el-select>
        <div v-if="form.type === 3" class="form-tip">
          数值阈值必须指定具体设备（后端不支持对「全部设备」比数值）
        </div>
        <div v-else-if="form.type === 2" class="form-tip">
          输入设备名或实体 ID 搜索；留空表示对所有设备生效
        </div>
      </el-form-item>

      <!-- 只有数值阈值才需要比较符和阈值 -->
      <template v-if="form.type === 3">
        <el-form-item label="触发条件" required>
          <div class="cond-row">
            <el-select v-model="form.operator" class="!w-130px">
              <el-option v-for="(v, k) in ALERT_OPERATOR" :key="k" :label="v.label" :value="k" />
            </el-select>
            <el-input-number v-model="form.threshold" :precision="2" :controls="false" class="!w-140px" />
            <span class="cond-unit">（数值）</span>
          </div>
        </el-form-item>
      </template>

      <el-form-item label="事件级别" prop="level">
        <el-radio-group v-model="form.level">
          <el-radio v-for="(v, k) in ALERT_LEVEL" :key="k" :value="Number(k)">{{ v.label }}</el-radio>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="通知渠道">
        <el-select v-model="form.notifyChannel" class="!w-full">
          <el-option
            v-for="(v, k) in ALERT_NOTIFY_CHANNEL"
            :key="k"
            :label="v.label"
            :value="Number(k)"
          />
        </el-select>
        <div class="form-tip">未配置 webhook 时事件仍会记录，只是不推送</div>
      </el-form-item>

      <el-form-item label="是否启用">
        <el-switch v-model="form.enabled" />
      </el-form-item>

      <el-form-item label="备注">
        <el-input
          v-model="form.remark"
          type="textarea"
          :rows="2"
          maxlength="256"
          show-word-limit
          placeholder="选填"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  ALERT_LEVEL,
  ALERT_NOTIFY_CHANNEL,
  ALERT_OPERATOR,
  ALERT_TYPE,
  createAlertRule,
  getAlertRule,
  updateAlertRule,
  type AlertRuleVO
} from '@/api/saas/iot/alert'
import { getInstanceSimpleList } from '@/api/saas/iot/instance'
import { getDeviceSimpleList } from '@/api/saas/iot/device'

defineOptions({ name: 'SaasIotAlertForm' })

const emit = defineEmits(['success'])

const visible = ref(false)
const loading = ref(false)
const submitting = ref(false)
const ruleId = ref<number>()
const formRef = ref()
const instanceOptions = ref<any[]>([])
const deviceOptions = ref<any[]>([])
const deviceLoading = ref(false)

const form = reactive<AlertRuleVO>({
  name: '',
  type: 3,
  targetId: undefined,
  operator: 'gte',
  threshold: undefined,
  level: 2,
  enabled: true,
  notifyChannel: 1,
  remark: ''
})

const rules = computed(() => ({
  name: [{ required: true, message: '规则名称不能为空', trigger: 'blur' }],
  type: [{ required: true, message: '请选择规则类型', trigger: 'change' }],
  level: [{ required: true, message: '请选择事件级别', trigger: 'change' }],
  // 数值阈值必须指定具体设备：后端 validateRule 里 type=3 且 targetId 为空会抛
  // ALERT_RULE_TARGET_REQUIRED（"必须指定监控对象，暂不支持全部对象"）。
  // 前端提前拦住，别让用户点了确定才看到 500 之外的业务错误。
  ...(form.type === 3
    ? { targetId: [{ required: true, message: '数值阈值规则必须选择监控设备', trigger: 'change' }] }
    : {})
}))

/** 切换类型时清掉不适用的字段，避免把上一次的 operator/threshold 一起提交 */
const handleTypeChange = () => {
  if (form.type !== 3) {
    form.operator = undefined
    form.threshold = undefined
  } else if (!form.operator) {
    form.operator = 'gte'
  }
  // targetId 的必填规则随类型变化，清一下上一次的校验提示
  formRef.value?.clearValidate?.(['targetId'])
}

const loadInstanceOptions = async () => {
  if (instanceOptions.value.length) return
  try {
    instanceOptions.value = (await getInstanceSimpleList()) || []
  } catch {
    instanceOptions.value = []
  }
}

/**
 * 设备远程搜索。
 *
 * 没传关键字时后端返回前 50 条（不是全量），所以即使一打开就触发也不会卡。
 * 输入时按 friendlyName / entityId 模糊匹配，最多 50 条。
 */
let deviceSearchTimer: any = null
const searchDevices = (keyword: string) => {
  // 300ms 防抖：每敲一个字就发一次请求，1.2 万条设备下后端会被打满
  if (deviceSearchTimer) clearTimeout(deviceSearchTimer)
  deviceSearchTimer = setTimeout(async () => {
    deviceLoading.value = true
    try {
      deviceOptions.value = (await getDeviceSimpleList({ keyword, limit: 50 })) || []
    } catch {
      deviceOptions.value = []
    } finally {
      deviceLoading.value = false
    }
  }, 300)
}

const open = async (id?: number) => {
  ruleId.value = id
  visible.value = true
  await loadInstanceOptions()
  // 预取一批设备，避免下拉打开是空的（后端默认 50 条）
  searchDevices('')
  // 重置表单
  Object.assign(form, {
    name: '',
    type: 3,
    targetId: undefined,
    operator: 'gte',
    threshold: undefined,
    level: 2,
    enabled: true,
    notifyChannel: 1,
    remark: ''
  })
  if (id) {
    loading.value = true
    try {
      const data = await getAlertRule(id)
      Object.assign(form, data)
    } finally {
      loading.value = false
    }
  }
  formRef.value?.clearValidate?.()
}

const handleSubmit = async () => {
  await formRef.value?.validate?.()
  submitting.value = true
  try {
    const payload = { ...form }
    if (ruleId.value) {
      payload.id = ruleId.value
      await updateAlertRule(payload)
      ElMessage.success('已保存')
    } else {
      await createAlertRule(payload)
      ElMessage.success('已创建')
    }
    visible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.form-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
}

.cond-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.cond-unit {
  font-size: 12px;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
}
</style>
