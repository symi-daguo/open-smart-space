<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="form.id ? '编辑工单 · ' + (form.ticketNo || '') : '新建售后工单'"
    width="min(760px, calc(100vw - 24px))"
    top="6vh"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="92px" v-loading="loading">
      <el-form-item label="客户" prop="customerId">
        <el-select
          v-model="form.customerId"
          placeholder="输入姓名 / 电话搜索客户"
          filterable
          remote
          clearable
          :remote-method="searchCustomers"
          :loading="customerLoading"
          class="!w-full"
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

      <el-form-item label="关联项目">
        <el-select
          v-model="form.projectId"
          placeholder="可空：跟项目无关的售后不选"
          filterable
          clearable
          :disabled="!form.customerId"
          :loading="projectLoading"
          class="!w-full"
        >
          <el-option
            v-for="p in projectOptions"
            :key="p.id"
            :label="`${p.name}${p.projectNo ? ' · ' + p.projectNo : ''}`"
            :value="p.id"
          />
          <el-option v-if="projectFallback" :label="projectFallback.label" :value="projectFallback.id" />
        </el-select>
      </el-form-item>

      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="联系人">
            <el-input v-model="form.contactName" placeholder="默认取客户姓名" maxlength="32" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="联系电话">
            <el-input v-model="form.contactPhone" placeholder="默认取客户电话" maxlength="20" />
          </el-form-item>
        </el-col>
      </el-row>

      <el-form-item label="服务地址">
        <el-input v-model="form.address" placeholder="默认取客户地址" maxlength="255" />
      </el-form-item>

      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="售后类型" prop="typeId">
            <el-select v-model="form.typeId" placeholder="选择类型" class="!w-full">
              <el-option v-for="t in typeOptions" :key="t.id" :label="t.name" :value="t.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="紧急程度">
            <el-radio-group v-model="form.urgency">
              <el-radio :value="1">普通</el-radio>
              <el-radio :value="2">紧急</el-radio>
            </el-radio-group>
          </el-form-item>
        </el-col>
      </el-row>

      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="设备序列号">
            <el-input v-model="form.sn" placeholder="SN（选填）" maxlength="128" clearable />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="设备型号">
            <el-input v-model="form.deviceModel" placeholder="型号（选填）" maxlength="128" clearable />
          </el-form-item>
        </el-col>
      </el-row>

      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="安装位置">
            <el-input v-model="form.installLocation" placeholder="如：主卧 / 客厅窗帘" maxlength="128" clearable />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="保修截止">
            <el-date-picker
              v-model="form.warrantyEndDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="选填"
              class="!w-full"
            />
          </el-form-item>
        </el-col>
      </el-row>

      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="产品编号">
            <el-input v-model="form.productId" placeholder="产品 ID（选填）" clearable />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="二次上门">
            <el-switch v-model="form.isSecondVisit" />
          </el-form-item>
        </el-col>
      </el-row>

      <el-form-item label="问题描述" prop="problemDesc">
        <el-input
          v-model="form.problemDesc"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          placeholder="按客户原话写，例如：主卧空调昨晚开始不制冷，出风口有异响"
        />
      </el-form-item>

      <el-form-item label="报修图片">
        <UploadImgs v-model="form.images" :limit="9" />
      </el-form-item>

      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="来源">
            <el-select v-model="form.source" class="!w-full">
              <el-option v-for="(v, k) in AFTERSALE_SOURCE" :key="k" :label="v.label" :value="Number(k)" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="备注">
            <el-input v-model="form.remark" placeholder="选填" maxlength="500" />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, nextTick } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { getCustomerPage, getCustomer } from '@/api/saas/customer'
import { getProjectPage } from '@/api/saas/project'
import {
  AFTERSALE_SOURCE,
  getAftersale,
  createAftersale,
  updateAftersale,
  getTypeList
} from '@/api/saas/aftersale'

defineOptions({ name: 'SaasAftersaleForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()

const customerOptions = ref<any[]>([])
const customerLoading = ref(false)
const projectOptions = ref<any[]>([])
const projectLoading = ref(false)
const projectFallback = ref<{ id: number; label: string } | null>(null)
const typeOptions = ref<any[]>([])

const emptyForm = () => ({
  id: undefined as number | undefined,
  ticketNo: '',
  customerId: undefined as number | undefined,
  projectId: undefined as number | undefined,
  contactName: '',
  contactPhone: '',
  address: '',
  typeId: undefined as number | undefined,
  problemDesc: '',
  images: [] as string[],
  productId: undefined as number | undefined,
  sn: '',
  deviceModel: '',
  installLocation: '',
  warrantyEndDate: '' as string,
  isSecondVisit: false,
  urgency: 1,
  source: 1,
  remark: ''
})

const form = ref<any>(emptyForm())

const rules: FormRules = {
  customerId: [{ required: true, message: '必须选择客户', trigger: 'change' }],
  typeId: [{ required: true, message: '必须选择售后类型', trigger: 'change' }],
  problemDesc: [{ required: true, message: '请填写问题描述', trigger: 'blur' }]
}

/** 远程搜客户：纯数字按手机号、其余按姓名（后端 name 只做 LOWER(name) LIKE） */
const searchCustomers = async (keyword: string) => {
  customerLoading.value = true
  try {
    // 纯数字按手机号查：后端 name 走 LOWER(name) LIKE，输手机号永远查不到人
    const kw = (keyword || '').trim()
    const data = await getCustomerPage({
      pageNo: 1,
      pageSize: 20,
      ...(/^\d{6,}$/.test(kw) ? { phone: kw } : { name: kw || undefined })
    })
    customerOptions.value = data?.list || []
  } finally {
    customerLoading.value = false
  }
}

const loadProjects = async (customerId?: number) => {
  projectOptions.value = []
  if (!customerId) return
  projectLoading.value = true
  try {
    const data = await getProjectPage({ pageNo: 1, pageSize: 50, customerId })
    projectOptions.value = data?.list || []
  } finally {
    projectLoading.value = false
  }
}

/** 选中客户后顺手把联系人/电话/地址带出来，客服不用再抄一遍 */
const handleCustomerChange = async (customerId?: number) => {
  form.value.projectId = undefined
  projectFallback.value = null
  if (!customerId) return
  const c = customerOptions.value.find((x) => x.id === customerId)
  if (c) {
    form.value.contactName = c.name || ''
    form.value.contactPhone = c.phone || ''
    form.value.address = c.address || ''
  }
  await loadProjects(customerId)
}

const open = async (id?: number) => {
  visible.value = true
  loading.value = true
  form.value = emptyForm()
  projectFallback.value = null
  try {
    if (typeOptions.value.length === 0) {
      typeOptions.value = ((await getTypeList()) || []).filter((t: any) => t.status === 0)
    }
    await searchCustomers('')

    if (id) {
      const d = await getAftersale(id)
      form.value = {
        id: d.id,
        ticketNo: d.ticketNo,
        customerId: d.customerId,
        projectId: d.projectId,
        contactName: d.contactName || '',
        contactPhone: d.contactPhone || '',
        address: d.address || '',
        typeId: d.typeId,
        problemDesc: d.problemDesc || '',
        images: d.images || [],
        productId: d.productId ?? undefined,
        sn: d.sn || '',
        deviceModel: d.deviceModel || '',
        installLocation: d.installLocation || '',
        warrantyEndDate: d.warrantyEndDate || '',
        isSecondVisit: !!d.isSecondVisit,
        urgency: d.urgency ?? 1,
        source: d.source ?? 1,
        remark: d.remark || ''
      }
      // 客户可能不在第一页搜索结果里，单独补一条保证回显
      if (d.customerId && !customerOptions.value.some((c) => c.id === d.customerId)) {
        const c = await getCustomer(d.customerId)
        if (c) customerOptions.value.unshift(c)
      }
      await loadProjects(d.customerId)
      // 项目可能已归档、不在下拉里，补一条只读回显，避免打开就变空
      if (d.projectId && !projectOptions.value.some((p) => p.id === d.projectId)) {
        projectFallback.value = { id: d.projectId, label: `项目 #${d.projectId}` }
      }
      // 类型被停用后仍然要能回显，否则编辑一打开类型就丢了
      if (d.typeId && !typeOptions.value.some((t) => t.id === d.typeId)) {
        typeOptions.value.push({ id: d.typeId, name: d.typeName || `类型 #${d.typeId}` })
      }
    }
    await nextTick()
    formRef.value?.clearValidate()
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const submit = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    const payload = {
      id: form.value.id,
      customerId: form.value.customerId,
      projectId: form.value.projectId || null,
      contactName: form.value.contactName || null,
      contactPhone: form.value.contactPhone || null,
      address: form.value.address || null,
      typeId: form.value.typeId,
      problemDesc: form.value.problemDesc,
      images: form.value.images || [],
      productId: form.value.productId || null,
      sn: form.value.sn || null,
      deviceModel: form.value.deviceModel || null,
      installLocation: form.value.installLocation || null,
      warrantyEndDate: form.value.warrantyEndDate || null,
      isSecondVisit: !!form.value.isSecondVisit,
      urgency: form.value.urgency,
      source: form.value.source,
      remark: form.value.remark || null
    }
    if (form.value.id) {
      await updateAftersale(payload)
      message.success('工单已更新')
    } else {
      await createAftersale(payload)
      message.success('工单已创建，等待派单')
    }
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
