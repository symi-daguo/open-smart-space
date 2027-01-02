<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="field-page">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="扩展字段决定了客户表单里「额外要填什么」"
      description="每个字段一行：编码是数据键（改了会连带迁移已填写的值），类型决定客户表单里用什么控件。停用的字段不出现在客户新增/编辑弹窗，但已有数据保留。"
    />

    <ContentWrap>
      <div class="toolbar-row">
        <span class="sub-hint">共 {{ list.length }} 个字段，其中启用 {{ enabledCount }} 个</span>
        <div>
          <el-button @click="getList">
            <Icon icon="ep:refresh" class="mr-5px" /> 刷新
          </el-button>
          <el-button
            type="primary"
            @click="fieldFormRef?.open()"
            v-hasPermi="['saas:customer:field:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增字段
          </el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="排序" min-width="100" align="center">
          <template #default="{ row, $index }">
            <el-button
              link
              :disabled="$index === 0"
              title="上移"
              @click="move($index, -1)"
              v-hasPermi="['saas:customer:field:update']"
            >
              <Icon icon="ep:top" />
            </el-button>
            <el-button
              link
              :disabled="$index === list.length - 1"
              title="下移"
              @click="move($index, 1)"
              v-hasPermi="['saas:customer:field:update']"
            >
              <Icon icon="ep:bottom" />
            </el-button>
          </template>
        </el-table-column>

        <el-table-column label="字段" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.fieldName }}</div>
            <div class="cell-sub mono">{{ row.fieldKey }}</div>
          </template>
        </el-table-column>

        <el-table-column label="类型" min-width="100" align="center">
          <template #default="{ row }">
            <el-tag effect="plain" round>{{ typeLabel(row.fieldType) }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column label="选项" min-width="180">
          <template #default="{ row }">
            <span v-if="row.options && row.options.length" class="cell-sub">
              {{ row.options.join(' / ') }}
            </span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>

        <el-table-column label="必填" min-width="80" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.required" type="warning" effect="light" size="small">必填</el-tag>
            <span v-else class="muted">选填</span>
          </template>
        </el-table-column>

        <el-table-column label="启用" min-width="90" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status === 0"
              @change="(val) => toggleStatus(row, val)"
              v-hasPermi="['saas:customer:field:update']"
            />
          </template>
        </el-table-column>

        <el-table-column label="创建时间" min-width="160" align="center">
          <template #default="{ row }">
            <span v-if="row.createTime" class="tabular-nums">
              {{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}
            </span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="150" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="fieldFormRef?.open(row)"
              v-hasPermi="['saas:customer:field:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:customer:field:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
<TableEmptyState>
          <el-empty description="还没有配置扩展字段，点右上角「新增字段」开始" />
        </TableEmptyState>
</template>
      </el-table>
    </ContentWrap>

    <!-- 新增 / 编辑弹窗单独拆成组件：本页已 250 行，dialog 再塞进来会破 400 行维护线 -->
    <CustomerFieldForm ref="fieldFormRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  CUSTOMER_FIELD_TYPES,
  getCustomerFieldList,
  updateCustomerField,
  deleteCustomerField,
  updateCustomerFieldSort,
  type CustomerFieldDefVO
} from '@/api/saas/customer'
import CustomerFieldForm from './CustomerFieldForm.vue'

defineOptions({ name: 'SaasCustomerField' })

useTitle('客户字段')

const message = useMessage()

const loading = ref(false)
const list = ref<CustomerFieldDefVO[]>([])
const fieldFormRef = ref<InstanceType<typeof CustomerFieldForm>>()
const enabledCount = computed(() => list.value.filter((item) => item.status === 0).length)

const typeLabel = (type?: string) =>
  (CUSTOMER_FIELD_TYPES as Record<string, { label: string }>)[type || 'text']?.label || type || '—'

const getList = async () => {
  loading.value = true
  try {
    list.value = (await getCustomerFieldList()) || []
  } finally {
    loading.value = false
  }
}

/**
 * 上下移：交换两行后，把整个数组按最终顺序重排 sort 一次性提交
 *
 * 不「只提交这两行」的原因：历史数据里 sort 可能大量重复（种子数据 1/2/3，
 * 手工插的是 0），只改两行第三行还会卡在中间，顺序看起来仍是乱的。
 */
const move = async (index: number, offset: number) => {
  const target = index + offset
  if (target < 0 || target >= list.value.length) return
  const next = [...list.value]
  const current = next[index]
  next[index] = next[target]
  next[target] = current
  list.value = next
  await updateCustomerFieldSort(next.map((item, i) => ({ id: item.id as number, sort: i + 1 })))
  message.success('顺序已保存')
}

const toggleStatus = async (row: CustomerFieldDefVO, enabled: boolean) => {
  await updateCustomerField({ ...row, status: enabled ? 0 : 1 })
  message.success(enabled ? '已启用' : '已停用，客户表单不再显示该字段')
  getList()
}

const handleDelete = async (row: CustomerFieldDefVO) => {
  await message.delConfirm(
    `删除「${row.fieldName}」会同时清掉所有客户在该字段上填过的值，且无法恢复。确定删除吗？`
  )
  await deleteCustomerField(row.id as number)
  message.success('已删除')
  getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.field-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.sub-hint {
  font-size: 12px;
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

.muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
