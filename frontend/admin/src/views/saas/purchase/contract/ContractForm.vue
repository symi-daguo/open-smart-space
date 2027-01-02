<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="formId ? '编辑采购合同 · ' + form.contractNo : '新建采购合同'"
    width="780px"
    top="8vh"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" v-loading="loading">
      <el-form-item label="合同号">
        <span class="no">{{ form.contractNo || '保存后生成（HT + 日期 + 序号）' }}</span>
      </el-form-item>
      <el-form-item label="供应商" prop="supplierId">
        <el-select v-model="form.supplierId" placeholder="选择供应商" filterable class="w-full">
          <el-option v-for="s in supplierOptions" :key="s.id" :label="s.name" :value="s.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="合同金额" prop="amount">
        <el-input-number v-model="form.amount" :min="0.01" :precision="2" :controls="false" class="w-full" />
        <div class="form-tip">关联采购单累计金额不得超过这个额度</div>
      </el-form-item>
      <el-form-item label="签订日期">
        <el-date-picker v-model="form.signDate" type="date" value-format="YYYY-MM-DD" class="w-full" />
      </el-form-item>
      <el-form-item label="有效期">
        <div class="range-row">
          <el-date-picker
            v-model="form.validFrom"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="开始"
            class="!w-200px"
          />
          <span class="range-sep">至</span>
          <el-date-picker
            v-model="form.validTo"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="结束"
            class="!w-200px"
          />
        </div>
      </el-form-item>
      <el-form-item label="附件地址">
        <el-input v-model="form.attachmentUrl" placeholder="合同扫描件的 URL 或相对路径" maxlength="512" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="512" show-word-limit />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">再想想</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存合同</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import {
  getSupplierSimpleList,
  getContract,
  createContract,
  updateContract
} from '@/api/saas/purchase'
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'SaasPurchaseContractForm' })

const emit = defineEmits(['success'])
const message = useMessage()
const userStore = useUserStore()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const formId = ref<number>()
const supplierOptions = ref<any[]>([])
const formRef = ref()

const emptyForm = () => ({
  id: undefined as number | undefined,
  deptId: userStore.getUser.deptId as number | undefined,
  contractNo: '',
  supplierId: undefined as number | undefined,
  amount: 0,
  signDate: undefined as string | undefined,
  validFrom: undefined as string | undefined,
  validTo: undefined as string | undefined,
  attachmentUrl: '',
  remark: ''
})

const form = ref<any>(emptyForm())

const rules = {
  supplierId: [{ required: true, message: '请选择供应商', trigger: 'change' }],
  amount: [{ required: true, message: '请填写合同金额', trigger: 'blur' }]
}

const open = async (id?: number) => {
  visible.value = true
  loading.value = true
  form.value = emptyForm()
  try {
    if (supplierOptions.value.length === 0) {
      supplierOptions.value = (await getSupplierSimpleList()) || []
    }
    if (id) {
      formId.value = id
      const detail = await getContract(id)
      form.value = {
        ...emptyForm(),
        id: detail.id,
        deptId: detail.deptId,
        contractNo: detail.contractNo,
        supplierId: detail.supplierId,
        amount: Number(detail.amount || 0),
        signDate: detail.signDate || undefined,
        validFrom: detail.validFrom || undefined,
        validTo: detail.validTo || undefined,
        attachmentUrl: detail.attachmentUrl || '',
        remark: detail.remark || ''
      }
      if (form.value.supplierId && !supplierOptions.value.some((s) => s.id === form.value.supplierId)) {
        supplierOptions.value.push({ id: form.value.supplierId, name: detail.supplierName || '供应商' })
      }
    } else {
      formId.value = undefined
    }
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
      id: formId.value,
      deptId: form.value.deptId,
      supplierId: form.value.supplierId,
      amount: Number(form.value.amount),
      signDate: form.value.signDate,
      validFrom: form.value.validFrom,
      validTo: form.value.validTo,
      attachmentUrl: form.value.attachmentUrl || undefined,
      remark: form.value.remark
    }
    if (formId.value) {
      await updateContract(payload)
      message.success('合同已更新')
    } else {
      await createContract(payload)
      message.success('合同已保存为草稿')
    }
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.no {
  font-size: 13px;
  font-weight: 600;
  color: var(--accent-text);
  font-variant-numeric: tabular-nums;
}

.form-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.6;
}

.range-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.range-sep {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
