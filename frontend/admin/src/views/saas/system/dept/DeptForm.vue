<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="formType === 'create' ? '新增部门' : '编辑部门'"
    width="560px"
    :close-on-click-modal="false"
    append-to-body
    @closed="resetForm"
  >
    <el-form ref="formRef" v-loading="formLoading" :model="formData" :rules="rules" label-width="96px">
      <el-form-item label="上级部门" prop="parentId">
        <el-tree-select
          v-model="formData.parentId"
          :data="treeData"
          :props="{ label: 'name', children: 'children' }"
          node-key="id"
          check-strictly
          clearable
          :render-after-expand="false"
          placeholder="留空表示顶层部门"
          class="!w-full"
        />
        <div class="form-tip">改动上级等于改动整棵树，保存后所有人的数据可见范围会跟着变</div>
      </el-form-item>

      <el-form-item label="部门名称" prop="name">
        <el-input v-model="formData.name" placeholder="例如：示例门店" maxlength="30" show-word-limit />
      </el-form-item>

      <el-form-item label="显示顺序" prop="sort">
        <el-input-number v-model="formData.sort" :min="0" :max="9999" controls-position="right" />
        <span class="form-tip inline">数字小的排前面</span>
      </el-form-item>

      <el-form-item label="负责人" prop="leaderUserId">
        <!-- 别让用户去系统用户列表里抄雪花 id：直接选人，清空提交 0 由后端归一为 null -->
        <el-select
          v-model="formData.leaderUserId"
          placeholder="可留空"
          filterable
          clearable
          class="!w-240px"
        >
          <el-option
            v-for="u in userOptions"
            :key="u.id"
            :label="u.nickname || u.username"
            :value="u.id"
          />
        </el-select>
        <span class="form-tip inline">留空表示暂无负责人</span>
      </el-form-item>

      <el-form-item label="联系电话" prop="phone">
        <el-input v-model="formData.phone" placeholder="门店电话" maxlength="20" />
      </el-form-item>

      <el-form-item label="邮箱" prop="email">
        <el-input v-model="formData.email" placeholder="可选" maxlength="50" />
      </el-form-item>

      <el-form-item label="状态" prop="status">
        <el-radio-group v-model="formData.status">
          <el-radio :value="0">启用</el-radio>
          <el-radio :value="1">停用</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createDept, updateDept, getDeptDetail, type DeptSaveVO, type DeptTreeVO } from '@/api/saas/system/dept'
import { getSimpleUserList } from '@/api/system/user'

defineOptions({ name: 'SaasSystemDeptForm' })

const props = defineProps<{
  modelValue: boolean
  formType: 'create' | 'update'
  /** 编辑时的部门编号 */
  deptId?: number
  /** 新增时的默认上级（点了树的「+」就是当前节点） */
  parentId?: number
  /** 上级可选项：整棵树，由页面传下来，避免这里再查一次 */
  treeData: DeptTreeVO[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'success'): void
}>()

const message = useMessage()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const formLoading = ref(false)
const formRef = ref()
const userOptions = ref<any[]>([])

/** 负责人下拉：人员表很小，首次打开拉一次就够；没权限时降级成空下拉，不挡住建部门 */
const loadUsers = async () => {
  if (userOptions.value.length > 0) return
  userOptions.value = (await getSimpleUserList().catch(() => [])) || []
}

const emptyForm = (): DeptSaveVO => ({
  id: undefined,
  name: '',
  parentId: undefined,
  sort: 0,
  leaderUserId: undefined,
  phone: '',
  email: '',
  status: 0
})

const formData = ref<DeptSaveVO>(emptyForm())

const rules = reactive({
  name: [{ required: true, message: '部门名称不能为空', trigger: 'blur' }]
})

// 每次打开都重置：上一次编辑残留的 id 会让「新增」变成「偷偷改了一个部门」
watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return
    formData.value = emptyForm()
    await loadUsers()
    if (props.formType === 'create') {
      formData.value.parentId = props.parentId || undefined
      return
    }
    if (!props.deptId) return
    formLoading.value = true
    try {
      const detail = await getDeptDetail(props.deptId)
      formData.value = {
        id: detail.id,
        name: detail.name,
        // 顶层是 0，前端下拉里用 undefined 表示「不选」更自然
        parentId: detail.parentId ? detail.parentId : undefined,
        sort: detail.sort ?? 0,
        leaderUserId: detail.leaderUserId || undefined,
        phone: detail.phone ?? '',
        email: detail.email ?? '',
        status: detail.status ?? 0
      }
    } finally {
      formLoading.value = false
    }
  }
)

const resetForm = () => {
  formRef.value?.resetFields()
  formData.value = emptyForm()
}

const submitForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  formLoading.value = true
  try {
    const payload: DeptSaveVO = {
      ...formData.value,
      parentId: formData.value.parentId || 0,
      // MyBatis-Plus 默认跳过 null 字段，清空负责人时提交 undefined 等于「没改」，
      // 所以清空必须显式送 0，让后端把负责人更新为 null
      leaderUserId: formData.value.leaderUserId || 0
    }
    if (props.formType === 'create') {
      await createDept(payload)
      message.success('部门已创建')
    } else {
      await updateDept(payload)
      message.success('部门已更新')
    }
    visible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
</script>

<style lang="scss" scoped>
.form-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 18px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  &.inline {
    margin-top: 0;
    margin-left: 12px;
  }
}
</style>
