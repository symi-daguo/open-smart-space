<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog v-model="visible" :title="form.id ? '编辑材料' : '新增材料'" width="620px" append-to-body>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="86px">
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="材料名称" prop="name">
            <el-input v-model="form.name" placeholder="例如：超五类网线" maxlength="128" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="型号" prop="model">
            <el-input v-model="form.model" placeholder="例如：CAT5E-305M" maxlength="64" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="分类" prop="category">
            <el-select v-model="form.category" placeholder="选择或输入分类" filterable allow-create clearable class="w-full">
              <el-option v-for="c in CATEGORY_PRESET" :key="c" :label="c" :value="c" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="单位" prop="unit">
            <el-select v-model="form.unit" placeholder="选择或输入单位" filterable allow-create clearable class="w-full">
              <el-option v-for="u in UNIT_PRESET" :key="u" :label="u" :value="u" />
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>
      <el-form-item label="规格" prop="spec">
        <el-input v-model="form.spec" placeholder="例如：0.5mm² 无氧铜" maxlength="128" />
      </el-form-item>
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="成本价" prop="costPrice">
            <el-input-number v-model="form.costPrice" :min="0" :precision="2" :step="1" controls-position="right" class="w-full" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="售价" prop="salePrice">
            <el-input-number v-model="form.salePrice" :min="0" :precision="2" :step="1" controls-position="right" class="w-full" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="供应商" prop="supplierId">
            <el-select v-model="form.supplierId" placeholder="可不填" filterable clearable class="w-full">
              <el-option v-for="s in supplierOptions" :key="s.id" :label="s.name" :value="s.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="状态" prop="status">
            <el-radio-group v-model="form.status">
              <el-radio :value="0">有效</el-radio>
              <el-radio :value="1">停用</el-radio>
            </el-radio-group>
          </el-form-item>
        </el-col>
      </el-row>
      <div class="form-hint">
        售价是配单时默认带出的单价（可改）；停用的材料不会出现在「方案配材」的选材列表里，但历史方案不受影响。
      </div>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { createMaterial, updateMaterial, getMaterial } from '@/api/saas/plan/material'
import { getSupplierSimpleList } from '@/api/saas/purchase'

defineOptions({ name: 'MaterialForm' })

const emit = defineEmits(['success'])
const message = useMessage()

/** 常用分类/单位预设，允许自由输入（各门店叫法不一样，不该被下拉锁死） */
const CATEGORY_PRESET = ['线缆', '管材', '支架', '辅材']
const UNIT_PRESET = ['米', '卷', '根', '个', '套', '箱']

const visible = ref(false)
const submitting = ref(false)
const formRef = ref()
const supplierOptions = ref<any[]>([])

const form = reactive<any>({
  id: undefined,
  name: '',
  model: '',
  category: '线缆',
  unit: '米',
  spec: '',
  costPrice: 0,
  salePrice: 0,
  supplierId: undefined,
  status: 0
})

const rules = {
  name: [{ required: true, message: '材料名称不能为空', trigger: 'blur' }]
}

const open = async (type: 'create' | 'update', id?: string) => {
  visible.value = true
  formRef.value?.resetFields()
  Object.assign(form, {
    id: undefined,
    name: '',
    model: '',
    category: '线缆',
    unit: '米',
    spec: '',
    costPrice: 0,
    salePrice: 0,
    supplierId: undefined,
    status: 0
  })
  if (type === 'update' && id) {
    const d = await getMaterial(id)
    Object.assign(form, {
      id: d.id,
      name: d.name,
      model: d.model,
      category: d.category,
      unit: d.unit,
      spec: d.spec,
      costPrice: Number(d.costPrice ?? 0),
      salePrice: Number(d.salePrice ?? 0),
      supplierId: d.supplierId,
      status: d.status ?? 0
    })
  }
}

const handleSubmit = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    if (form.id) {
      await updateMaterial(form)
    } else {
      await createMaterial(form)
    }
    message.success('保存成功')
    visible.value = false
    emit('success')
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  supplierOptions.value = (await getSupplierSimpleList()) || []
})

defineExpose({ open })
</script>

<style lang="scss" scoped>
.form-hint {
  margin-left: 86px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
