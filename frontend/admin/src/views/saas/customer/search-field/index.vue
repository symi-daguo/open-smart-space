<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="search-field-page">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="搜索字段决定「客户列表上能按什么筛选」"
      description="每条配置对应客户列表筛选区里的一个控件。维度是固定的（后端要拿它对应到真实的数据列），能改的是显示名、下拉候选和顺序。客户姓名 / 联系电话 / 项目名称 / 客户状态 / 归属人是常驻筛选，不在这里配置。停用后业务员的列表上不再出现这个筛选框。"
    />

    <ContentWrap>
      <div class="toolbar-row">
        <span class="sub-hint">
          共 {{ list.length }} 个筛选条件，其中启用 {{ enabledCount }} 个
        </span>
        <div>
          <el-button @click="getList">
            <Icon icon="ep:refresh" class="mr-5px" /> 刷新
          </el-button>
          <el-button
            type="primary"
            @click="formRef?.open()"
            v-hasPermi="['saas:customer:search-field:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增筛选条件
          </el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="排序" width="110" align="center">
          <template #default="{ $index }">
            <el-button
              link
              :disabled="$index === 0"
              title="上移"
              @click="move($index, -1)"
              v-hasPermi="['saas:customer:search-field:update']"
            >
              <Icon icon="ep:top" />
            </el-button>
            <el-button
              link
              :disabled="$index === list.length - 1"
              title="下移"
              @click="move($index, 1)"
              v-hasPermi="['saas:customer:search-field:update']"
            >
              <Icon icon="ep:bottom" />
            </el-button>
          </template>
        </el-table-column>

        <el-table-column label="筛选条件" min-width="240">
          <template #default="{ row }">
            <div class="cell-main">{{ row.fieldLabel }}</div>
            <div class="cell-sub mono">{{ row.fieldKey }}</div>
          </template>
        </el-table-column>

        <el-table-column label="控件类型" width="110" align="center">
          <template #default="{ row }">
            <el-tag effect="plain" round>{{ typeLabel(row.fieldType) }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column label="下拉候选" width="280">
          <template #default="{ row }">
            <span v-if="row.options && row.options.length" class="cell-sub">
              {{ row.options.join(' / ') }}
            </span>
            <span v-else-if="row.fieldType === 2" class="muted">系统内置</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>

        <el-table-column label="启用" width="90" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled === 1"
              @change="(val) => toggleEnabled(row, val as boolean)"
              v-hasPermi="['saas:customer:search-field:update']"
            />
          </template>
        </el-table-column>

        <el-table-column label="操作" width="140" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="formRef?.open(row)"
              v-hasPermi="['saas:customer:search-field:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:customer:search-field:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
<TableEmptyState>
          <el-empty description="还没有配置筛选条件，点右上角「新增筛选条件」开始" />
        </TableEmptyState>
</template>
      </el-table>
    </ContentWrap>

    <SearchFieldForm ref="formRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import {
  SEARCH_FIELD_TYPES,
  getSearchFieldList,
  deleteSearchField,
  updateSearchField,
  updateSearchFieldSort,
  type CustomerSearchFieldVO
} from '@/api/saas/customer'
import SearchFieldForm from './SearchFieldForm.vue'

defineOptions({ name: 'SaasCustomerSearchField' })

useTitle('搜索字段')

const message = useMessage()

const loading = ref(false)
const list = ref<CustomerSearchFieldVO[]>([])
const formRef = ref<InstanceType<typeof SearchFieldForm>>()
const enabledCount = computed(() => list.value.filter((item) => item.enabled === 1).length)

const typeLabel = (type?: number) =>
  (SEARCH_FIELD_TYPES as Record<number, { label: string }>)[type || 1]?.label || '—'

const getList = async () => {
  loading.value = true
  try {
    list.value = (await getSearchFieldList()) || []
  } finally {
    loading.value = false
  }
}

/**
 * 上下移：交换两行后把整个数组按最终顺序重排 sort 一次性提交
 *
 * 不「只提交这两行」：历史 sort 可能大量重复（种子数据 1/2/3，手工插入是 0），
 * 只改两行第三行还卡在中间，顺序看起来仍然是乱的。
 */
const move = async (index: number, offset: number) => {
  const target = index + offset
  if (target < 0 || target >= list.value.length) return
  const next = [...list.value]
  const current = next[index]
  next[index] = next[target]
  next[target] = current
  list.value = next
  await updateSearchFieldSort(next.map((item, i) => ({ id: item.id as number, sort: i + 1 })))
  message.success('顺序已保存')
}

const toggleEnabled = async (row: CustomerSearchFieldVO, enabled: boolean) => {
  await updateSearchField({ ...row, enabled: enabled ? 1 : 0 })
  message.success(enabled ? '已启用' : '已停用，客户列表不再显示该筛选框')
  getList()
}

const handleDelete = async (row: CustomerSearchFieldVO) => {
  await message.delConfirm(`确定删除筛选条件「${row.fieldLabel}」吗？删除后业务员的客户列表上不再有这个筛选框。`)
  await deleteSearchField(row.id as number)
  message.success('已删除')
  getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.search-field-page {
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
</style>
