<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formData.id ? '编辑空间' : '新增空间'"
    width="560px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form ref="formRef" :model="formData" :rules="rules" label-width="96px">
      <el-form-item label="上级空间" prop="parentId">
        <el-tree-select
          v-model="formData.parentId"
          :data="parentOptions"
          check-strictly
          clearable
          :render-after-expand="false"
          placeholder="不选则建在根上（城市级）"
          class="!w-full"
        />
        <div class="form-hint">
          选中的节点就是新空间的父级；层级最多 {{ MAX_SPACE_LEVEL }} 层，超过会被后端拒绝
        </div>
      </el-form-item>

      <el-form-item label="空间名称" prop="name">
        <el-input v-model="formData.name" placeholder="例如：客厅" maxlength="64" show-word-limit />
        <div class="form-hint">同一父级下不能重名，不同项目 / 不同父级可以同名</div>
      </el-form-item>

      <el-form-item label="空间类型" prop="spaceType">
        <el-select v-model="formData.spaceType" class="!w-full" placeholder="请选择">
          <el-option
            v-for="(v, k) in SPACE_TYPE"
            :key="k"
            :label="v.label"
            :value="Number(k)"
          />
        </el-select>
      </el-form-item>

      <el-form-item label="排序" prop="sort">
        <el-input-number v-model="formData.sort" :min="0" :max="9999" controls-position="right" />
        <span class="form-hint inline">同级里数字小的排前面</span>
      </el-form-item>

      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="2"
          maxlength="256"
          show-word-limit
          placeholder="选填：朝向、控制面板位置、施工注意等"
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
  MAX_SPACE_LEVEL,
  SPACE_TYPE,
  createSpace,
  updateSpace,
  type SpaceVO
} from '@/api/saas/iot/space'

defineOptions({ name: 'SaasIotSpaceForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formRef = ref()

/** 打开表单时由父页面带进来：项目 id、当前项目全部空间（用来拼上级下拉）、要编辑的空间 */
const projectId = ref<number>()
const spaceList = ref<SpaceVO[]>([])
const editingId = ref<number>()

const emptyForm = (): SpaceVO => ({
  projectId: 0,
  parentId: undefined,
  name: '',
  spaceType: 4,
  sort: 0,
  remark: ''
})

const formData = ref<SpaceVO>(emptyForm())

const rules = reactive({
  name: [{ required: true, message: '空间名称不能为空', trigger: 'blur' }],
  spaceType: [{ required: true, message: '请选择空间类型', trigger: 'change' }]
})

/**
 * 上级下拉的选项
 *
 * 两件事必须做，否则用户能选出一个把树搞坏的父级：
 *   ① 编辑时禁用「自己」—— 自己不能当自己的父级；
 *   ② 编辑时禁用「自己的所有子孙」—— 挂过去会形成环，整棵子树从此遍历不到。
 * 判断子孙用 path 前缀（后端维护的物化路径），不要去递归 children。
 */
const parentOptions = computed(() => {
  const excluded = new Set<number>()
  if (editingId.value) {
    const self = spaceList.value.find((s) => s.id === editingId.value)
    excluded.add(editingId.value)
    if (self?.path) {
      spaceList.value.forEach((s) => {
        if (s.id !== self.id && s.path?.startsWith(self.path!)) {
          excluded.add(s.id!)
        }
      })
    }
  }

  const nodes = new Map<number, any>()
  spaceList.value.forEach((s) => {
    nodes.set(s.id!, {
      value: s.id,
      label: s.name,
      disabled: excluded.has(s.id!),
      children: []
    })
  })
  const roots: any[] = []
  spaceList.value.forEach((s) => {
    const node = nodes.get(s.id!)
    const parent = s.parentId ? nodes.get(s.parentId) : undefined
    if (parent) parent.children.push(node)
    else roots.push(node)
  })
  // 空的 children 会让 el-tree-select 显示成可展开的样子，去掉更干净
  const prune = (list: any[]) => {
    list.forEach((n) => {
      if (n.children.length === 0) delete n.children
      else prune(n.children)
    })
  }
  prune(roots)
  return roots
})

interface OpenOptions {
  projectId: number
  spaceList: SpaceVO[]
  space?: SpaceVO
  parentId?: number
}

const open = (options: OpenOptions) => {
  projectId.value = options.projectId
  spaceList.value = options.spaceList || []
  dialogVisible.value = true
  formRef.value?.clearValidate()

  if (options.space) {
    editingId.value = options.space.id
    formData.value = {
      ...emptyForm(),
      id: options.space.id,
      projectId: options.projectId,
      // parentId 为 0 时下拉要显示空，而不是显示一个 id 为 0 的假节点
      parentId: options.space.parentId ? options.space.parentId : undefined,
      name: options.space.name,
      spaceType: options.space.spaceType,
      sort: options.space.sort ?? 0,
      remark: options.space.remark
    }
  } else {
    editingId.value = undefined
    formData.value = {
      ...emptyForm(),
      projectId: options.projectId,
      parentId: options.parentId
    }
  }
}
defineExpose({ open })

const submitForm = async () => {
  if (!formRef.value) return
  const valid = await formRef.value.validate()
  if (!valid) return

  formLoading.value = true
  try {
    const payload: SpaceVO = {
      projectId: projectId.value!,
      parentId: formData.value.parentId ?? 0,
      name: formData.value.name.trim(),
      spaceType: formData.value.spaceType,
      sort: formData.value.sort ?? 0,
      remark: formData.value.remark
    }
    if (formData.value.id) {
      await updateSpace({ ...payload, id: formData.value.id })
      message.success('空间已更新')
    } else {
      await createSpace(payload)
      message.success('空间已创建')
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
}
</style>
