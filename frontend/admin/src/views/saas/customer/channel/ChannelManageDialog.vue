<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    title="管理渠道"
    width="720px"
    append-to-body
    :close-on-click-modal="false"
  >
    <div class="dialog-toolbar">
      <span class="hint">
        渠道停用后不再出现在「新建客户」的下拉里，历史客户与统计不受影响。
        还有客户挂着的渠道不允许删除。
      </span>
      <el-button type="primary" plain @click="formRef?.open()">
        <Icon icon="ep:plus" class="mr-5px" /> 新增渠道
      </el-button>
    </div>

    <el-table v-loading="loading" :data="list" class="saas-table" row-key="id" max-height="440">
      <el-table-column label="渠道名称" min-width="160">
        <template #default="{ row }">
          <div class="cell-main">{{ row.name }}</div>
          <div v-if="row.code" class="cell-sub mono">{{ row.code }}</div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-switch
            :model-value="row.enabled === 1"
            @change="(val) => toggleEnabled(row, val as boolean)"
            v-hasPermi="['saas:customer:channel:update']"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="center">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            @click="formRef?.open(row)"
            v-hasPermi="['saas:customer:channel:update']"
          >
            编辑
          </el-button>
          <el-button
            link
            type="danger"
            @click="handleDelete(row)"
            v-hasPermi="['saas:customer:channel:delete']"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
<TableEmptyState>
        <el-empty description="还没有渠道，点右上角「新增渠道」开始" />
      </TableEmptyState>
</template>
    </el-table>

    <template #footer>
      <el-button @click="dialogVisible = false">关闭</el-button>
    </template>

    <ChannelForm ref="formRef" @success="handleSuccess" />
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import {
  deleteCustomerChannel,
  getCustomerChannelList,
  updateCustomerChannel,
  type CustomerChannelVO
} from '@/api/saas/customer'
import ChannelForm from './ChannelForm.vue'

/**
 * 渠道管理弹窗
 *
 * 从 index.vue 拆出来：渠道卡片页已经 400 行上下，
 * 再把「列表 + 新增 + 编辑 + 删除」塞进去必然破线。
 */
defineOptions({ name: 'CustomerChannelManageDialog' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const loading = ref(false)
const list = ref<CustomerChannelVO[]>([])
const formRef = ref<InstanceType<typeof ChannelForm>>()

const getList = async () => {
  loading.value = true
  try {
    list.value = (await getCustomerChannelList()) || []
  } finally {
    loading.value = false
  }
}

const open = async () => {
  dialogVisible.value = true
  await getList()
}
defineExpose({ open })

/** 子弹窗保存成功后：刷新本列表 + 通知父页面刷新卡片统计 */
const handleSuccess = () => {
  getList()
  emit('success')
}

const toggleEnabled = async (row: CustomerChannelVO, enabled: boolean) => {
  await updateCustomerChannel({ ...row, enabled: enabled ? 1 : 0 })
  message.success(enabled ? '已启用' : '已停用')
  handleSuccess()
}

const handleDelete = async (row: CustomerChannelVO) => {
  await message.delConfirm(
    `确定删除渠道「${row.name}」吗？如果已有客户挂在它下面，系统会拒绝删除并提示改成「停用」。`
  )
  await deleteCustomerChannel(row.id as number)
  message.success('已删除')
  handleSuccess()
}
</script>

<style lang="scss" scoped>
.dialog-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.hint {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
</style>
