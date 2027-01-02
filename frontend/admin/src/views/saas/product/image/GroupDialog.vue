<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="formData.id ? '编辑图片分组' : '新增图片分组'"
    width="480px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="90px" v-loading="loading">
      <el-form-item label="分组名称" prop="name">
        <el-input
          v-model="formData.name"
          maxlength="64"
          show-word-limit
          placeholder="例如：智能照明 / 开关面板"
        />
      </el-form-item>
      <el-form-item label="上级分组" prop="parentId">
        <el-select v-model="formData.parentId" class="w-full" placeholder="不选则作为一级分组">
          <el-option :value="0" label="（无，作为一级分组）" />
          <el-option
            v-for="g in parentOptions"
            :key="g.id"
            :label="g.name"
            :value="g.id!"
            :disabled="g.disabled"
          />
        </el-select>
        <div class="form-tip">
          只支持两级。上级分组里不会出现自己和自己下面的分组 —— 那样这一支会从树上消失。
        </div>
      </el-form-item>
      <el-form-item label="排序" prop="sort">
        <el-input-number v-model="formData.sort" :min="0" :controls="false" class="w-full" />
        <div class="form-tip">数字小的排前面</div>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="2" maxlength="255" show-word-limit />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="loading" @click="submit">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import {
  createImageGroup,
  updateImageGroup,
  type ProductImageGroupVO
} from '@/api/saas/product/image'

defineOptions({ name: 'ProductImageGroupDialog' })

const props = defineProps<{
  /** 完整分组树，用来算「上级分组」的候选项 */
  tree: ProductImageGroupVO[]
}>()

const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const formRef = ref()
const editingId = ref<string>()

const formData = reactive<ProductImageGroupVO>({
  id: undefined,
  name: '',
  parentId: 0,
  sort: undefined,
  remark: ''
})

const rules = {
  name: [{ required: true, message: '分组名称不能为空', trigger: 'blur' }]
}

/**
 * 上级分组候选：只列一级分组
 *
 * 编辑时把自己排除掉（后端也会拦，但前端先不让选，省一次报错）。
 * 子分组天然不在一级列表里，所以「不能设成自己的后代」在 UI 上就成立了一半。
 */
const parentOptions = computed(() => {
  const options: { id?: string; name: string; disabled: boolean }[] = []
  for (const g of props.tree || []) {
    options.push({ id: g.id, name: g.name, disabled: g.id === editingId.value })
  }
  return options
})

const open = (row?: ProductImageGroupVO, parentId?: string) => {
  visible.value = true
  editingId.value = row?.id
  formData.id = row?.id
  formData.name = row?.name || ''
  formData.parentId = row ? row.parentId || 0 : parentId || 0
  formData.sort = row?.sort
  formData.remark = row?.remark || ''
  formRef.value?.clearValidate()
}
defineExpose({ open })

const submit = async () => {
  const valid = await formRef.value?.validate()
  if (!valid) return
  loading.value = true
  try {
    if (formData.id) {
      await updateImageGroup({ ...formData })
      message.success('分组已更新')
    } else {
      await createImageGroup({ ...formData })
      message.success('分组已创建')
    }
    visible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
</script>

<style lang="scss" scoped>
.form-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
