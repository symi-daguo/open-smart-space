<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <Dialog v-model="dialogVisible" :title="title" width="680px">
    <el-form
      ref="formRef"
      v-loading="formLoading"
      :model="formData"
      :rules="rules"
      label-width="90px"
    >
      <el-form-item label="员工">
        <el-tag>{{ userName || '未选择' }}</el-tag>
      </el-form-item>
      <el-form-item :label="isDeny ? '拒绝权限' : '授予权限'" prop="menuIds">
        <el-card class="w-full h-300px !overflow-y-scroll" shadow="never">
          <el-tree
            ref="treeRef"
            :data="tree"
            :props="treeProps"
            node-key="id"
            show-checkbox
            :default-expand-all="false"
            :expand-on-click-node="false"
            empty-text="没有可授予的按钮权限"
          >
            <template #default="{ data }">
              <span class="node-row">
                <span class="node-name">{{ data.name }}</span>
                <span v-if="data.permission" class="node-perm">{{ data.permission }}</span>
                <el-tag v-if="data.fromRole" size="small" type="info" class="node-tag">
                  角色已有{{ data.roleNames ? '：' + data.roleNames : '' }}
                </el-tag>
                <el-tag v-if="data.grantType === 1" size="small" type="success" class="node-tag">
                  已额外授予
                </el-tag>
                <el-tag v-if="data.grantType === 2" size="small" type="danger" class="node-tag">
                  已显式拒绝
                </el-tag>
              </span>
            </template>
          </el-tree>
        </el-card>
        <div class="form-tip">
          只能选到「按钮」级权限。{{ isDeny
            ? '显式拒绝优先于角色：角色给了的权限也会被拿掉。'
            : '角色已经带来的权限不可重复授予（会置灰）。' }}
        </div>
      </el-form-item>
      <el-form-item label="到期时间">
        <el-date-picker
          v-model="formData.expireTime"
          type="datetime"
          value-format="YYYY-MM-DD HH:mm:ss"
          placeholder="留空表示永久有效"
          class="!w-260px"
        />
      </el-form-item>
      <el-form-item label="授权原因" prop="reason">
        <el-input
          v-model="formData.reason"
          type="textarea"
          :rows="3"
          maxlength="200"
          show-word-limit
          placeholder="例如：本月对账，临时开通财务报表（审计要求，必填）"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="formLoading" type="primary" @click="submitForm">确 定</el-button>
      <el-button @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>
<script lang="ts" setup>
import type { GrantCandidateVO, GrantSaveVO } from '@/api/saas/system/user-grant'
import { grantUserPermission } from '@/api/saas/system/user-grant'

defineOptions({ name: 'SaasUserGrantForm' })

const props = defineProps<{
  /** 1 额外授予 2 显式拒绝 */
  grantType: number
  /** 员工编号 */
  userId?: number
  /** 员工姓名，仅用于展示 */
  userName?: string
  /** 可授予权限树（已带「角色已有 / 已配置」标记） */
  tree: GrantCandidateVO[]
}>()

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formRef = ref()
const treeRef = ref()

/** 节点类型：只有按钮（type=3）才能勾选提交 */
const MENU_TYPE_BUTTON = 3

const isDeny = computed(() => props.grantType === 2)
const title = computed(() => (isDeny.value ? '显式拒绝权限' : '额外授予权限'))

const formData = reactive({
  menuIds: [] as number[],
  expireTime: undefined as string | undefined,
  reason: ''
})

const rules = reactive({
  menuIds: [
    {
      required: true,
      validator: (_rule: unknown, _value: unknown, callback: (e?: Error) => void) => {
        const checked = collectCheckedMenuIds()
        // 勾了目录但一个按钮都没选（比如整棵目录下的按钮都被置灰）时也要拦住，
        // 否则后端会报「请至少选择一个权限点」，提示绕了一圈
        callback(checked.length > 0 ? undefined : new Error('请至少选择一个权限点'))
      },
      trigger: 'change'
    }
  ],
  reason: [{ required: true, message: '请填写授权原因（审计要求）', trigger: 'blur' }]
})

/**
 * 置灰规则：
 *   1. 已经配过个体授权的节点（不论授予还是拒绝）→ 先撤销再改类型，避免「点了没反应」
 *   2. 授予模式下，角色已经带来的节点 → 授了也是重复，而且会让人误以为撤销就能收回权限
 * 目录/菜单节点不置灰，否则勾不了子按钮。
 */
const treeProps = computed(() => ({
  label: 'name',
  children: 'children',
  disabled: (data: GrantCandidateVO) => {
    // 只有叶子（按钮）才参与置灰判断
    if (data.children && data.children.length > 0) {
      return false
    }
    if (data.type !== MENU_TYPE_BUTTON) {
      return false
    }
    if (data.grantType) {
      return true
    }
    return !isDeny.value && data.fromRole === true
  }
}))

/** 把树拍平，用于「勾选的是不是按钮」与默认选中的回填 */
const flatMap = computed(() => {
  const map = new Map<number, GrantCandidateVO>()
  const walk = (nodes: GrantCandidateVO[]) => {
    nodes.forEach((node) => {
      map.set(node.id, node)
      if (node.children) {
        walk(node.children)
      }
    })
  }
  walk(props.tree || [])
  return map
})

const collectCheckedMenuIds = (): number[] => {
  const checked = (treeRef.value?.getCheckedKeys(false) || []) as number[]
  return checked.filter((id) => flatMap.value.get(id)?.type === MENU_TYPE_BUTTON)
}

/** 打开弹窗（由父组件调用） */
const open = () => {
  dialogVisible.value = true
  formData.menuIds = []
  formData.expireTime = undefined
  formData.reason = ''
  formRef.value?.resetFields()
  // 树节点数据是父组件传进来的，重开时必须清掉上一次的勾选
  nextTick(() => treeRef.value?.setCheckedKeys([]))
}
defineExpose({ open })

const submitForm = async () => {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  const menuIds = collectCheckedMenuIds()
  if (menuIds.length === 0) {
    message.warning('请至少选择一个按钮权限')
    return
  }
  formLoading.value = true
  try {
    const data: GrantSaveVO = {
      userId: props.userId!,
      menuIds,
      grantType: props.grantType,
      expireTime: formData.expireTime,
      reason: formData.reason.trim()
    }
    await grantUserPermission(data)
    message.success(isDeny.value ? '已加入显式拒绝' : '已额外授予')
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
</script>

<style lang="scss" scoped>
.node-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.node-name {
  color: var(--text-primary, var(--color-palette-17407f));
}

.node-perm {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-family: var(--el-font-family-mono, monospace);
}

.node-tag {
  transform: scale(0.9);
}

.form-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 18px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
