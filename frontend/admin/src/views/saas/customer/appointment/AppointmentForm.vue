<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="form.id ? '编辑预约' : '新增预约'"
    width="560px"
    append-to-body
    :close-on-click-modal="false"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
      <el-form-item label="关联客户">
        <el-select
          v-model="form.customerId"
          filterable
          remote
          clearable
          reserve-keyword
          :remote-method="searchCustomer"
          :loading="customerLoading"
          placeholder="输入姓名或手机号搜索（散客可留空）"
          class="w-full"
          @change="handleCustomerChange"
        >
          <el-option
            v-for="c in customerOptions"
            :key="c.id"
            :label="`${c.name}${c.phone ? ' · ' + c.phone : ''}`"
            :value="c.id"
          />
        </el-select>
      </el-form-item>

      <el-form-item label="客户姓名" prop="customerName">
        <el-input v-model="form.customerName" maxlength="64" placeholder="到店人的称呼" />
      </el-form-item>

      <el-form-item label="联系电话" prop="phone">
        <el-input v-model="form.phone" maxlength="11" placeholder="11 位手机号，可留空" />
      </el-form-item>

      <el-form-item label="预约时间" prop="appointTime">
        <el-date-picker
          v-model="form.appointTime"
          type="datetime"
          value-format="YYYY-MM-DD HH:mm:ss"
          format="YYYY-MM-DD HH:mm"
          placeholder="选择到店时间"
          class="!w-100%"
        />
        <div class="form-hint-block">
          同一门店同一时间前后 30 分钟内已有有效预约时，保存会被拒绝并提示冲突对象。
        </div>
      </el-form-item>

      <el-form-item label="门店">
        <el-tree-select
          v-model="form.storeId"
          :data="deptList"
          :props="{ label: 'name', value: 'id', children: 'children' }"
          check-strictly
          default-expand-all
          clearable
          placeholder="不选则归到当前登录人的门店"
          class="w-full"
        />
      </el-form-item>

      <el-form-item label="备注">
        <el-input
          v-model="form.remark"
          type="textarea"
          :rows="2"
          maxlength="512"
          show-word-limit
          placeholder="到店人数、要看的样板间、需要准备的材料…"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { getCustomerPage, createAppointment, updateAppointment } from '@/api/saas/customer'
import { getSimpleDeptList } from '@/api/system/dept'

/**
 * 门店预约 新增 / 编辑弹窗
 *
 * 时段冲突由后端判定（APPOINTMENT_TIME_CONFLICT），前端不做本地预判：
 * 前端只能看到「已经拉到的那一页」，用它判断冲突会漏掉未加载的行，
 * 结果就是「前端说没问题、后端拒绝」，用户会以为系统坏了。
 */
defineOptions({ name: 'CustomerAppointmentForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref()
const deptList = ref<any[]>([])
const customerOptions = ref<any[]>([])
const customerLoading = ref(false)

const form = reactive<any>({
  id: undefined,
  customerId: undefined,
  customerName: '',
  phone: '',
  appointTime: undefined,
  storeId: undefined,
  remark: ''
})

const rules = {
  customerName: [{ required: true, message: '客户姓名不能为空', trigger: 'blur' }],
  appointTime: [{ required: true, message: '请选择预约时间', trigger: 'change' }],
  phone: [
    {
      pattern: /^1[3-9]\d{9}$/,
      message: '手机号格式不正确',
      trigger: 'blur'
    }
  ]
}

const reset = () => {
  form.id = undefined
  form.customerId = undefined
  form.customerName = ''
  form.phone = ''
  form.appointTime = undefined
  form.storeId = undefined
  form.remark = ''
  customerOptions.value = []
  formRef.value?.clearValidate()
}

const open = async (row?: any) => {
  reset()
  if (deptList.value.length === 0) {
    deptList.value = (await getSimpleDeptList().catch(() => [])) || []
  }
  if (row) {
    form.id = row.id
    form.customerId = row.customerId
    form.customerName = row.customerName
    form.phone = row.phone
    form.appointTime = row.appointTime
    form.storeId = row.storeId
    form.remark = row.remark
    // 编辑时把已关联的客户塞进候选，否则下拉里看不到当前值对应的名字
    if (row.customerId) {
      customerOptions.value = [{ id: row.customerId, name: row.customerName, phone: row.phone }]
    }
  }
  dialogVisible.value = true
}
defineExpose({ open })

/** 远程搜客户：没有客户查询权限的账号直接返回空，不让它每次输入都吃一个 403 */
const searchCustomer = async (keyword: string) => {
  if (!keyword) {
    customerOptions.value = []
    return
  }
  customerLoading.value = true
  try {
    const data = await getCustomerPage({ pageNo: 1, pageSize: 20, name: keyword }).catch(() => null)
    customerOptions.value = data?.list || []
  } finally {
    customerLoading.value = false
  }
}

/** 选中客户后自动回填姓名与手机号：前台不需要再手敲一遍，也避免与客户档案不一致 */
const handleCustomerChange = (id?: number) => {
  const hit = customerOptions.value.find((c) => c.id === id)
  if (hit) {
    form.customerName = hit.name
    form.phone = hit.phone || ''
  }
}

const submitForm = async () => {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const data = {
      id: form.id,
      customerId: form.customerId,
      customerName: form.customerName,
      phone: form.phone || undefined,
      appointTime: form.appointTime,
      storeId: form.storeId,
      remark: form.remark
    }
    if (form.id) {
      await updateAppointment(data)
      message.success('预约已更新')
    } else {
      await createAppointment(data)
      message.success('预约已创建')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}
</script>

<style lang="scss" scoped>
.form-hint-block {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
