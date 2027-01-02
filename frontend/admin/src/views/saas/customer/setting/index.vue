<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="setting-page">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="客户设置：客户表单与客户池流转用的候选值"
      description="左侧是分类，右侧是该分类下的选项。这里只保留本项目实际用到的 6 组，配了没人使用的字典只会变成没人维护的空表。停用的选项不再出现在客户表单下拉里，已填在客户上的历史值不受影响。"
    />

    <ContentWrap>
      <el-row :gutter="16">
        <!-- 左侧分类 -->
        <el-col :xs="24" :md="6">
          <div class="group-list">
            <div
              v-for="group in groups"
              :key="group.dictKey"
              class="group-item"
              :class="{ 'is-active': group.dictKey === activeKey }"
              @click="activeKey = group.dictKey"
            >
              <span class="group-label">{{ group.dictLabel }}</span>
              <span class="group-count">{{ group.options.length }}</span>
            </div>
          </div>
        </el-col>

        <!-- 右侧选项 -->
        <el-col :xs="24" :md="18">
          <div class="toolbar-row">
            <span class="sub-hint">
              「{{ currentGroup?.dictLabel || '—' }}」共 {{ options.length }} 个选项
            </span>
            <div>
              <el-button
                type="primary"
                plain
                @click="openForm()"
                v-hasPermi="['saas:customer:setting:create']"
              >
                <Icon icon="ep:plus" class="mr-5px" /> 新增选项
              </el-button>
            </div>
          </div>

          <el-table v-loading="loading" :data="options" class="saas-table" row-key="id">
            <el-table-column label="排序" width="110" align="center">
              <template #default="{ $index }">
                <el-button
                  link
                  :disabled="$index === 0"
                  title="上移"
                  @click="move($index, -1)"
                  v-hasPermi="['saas:customer:setting:update']"
                >
                  <Icon icon="ep:top" />
                </el-button>
                <el-button
                  link
                  :disabled="$index === options.length - 1"
                  title="下移"
                  @click="move($index, 1)"
                  v-hasPermi="['saas:customer:setting:update']"
                >
                  <Icon icon="ep:bottom" />
                </el-button>
              </template>
            </el-table-column>

            <el-table-column label="选项名称" prop="dictLabel" min-width="160">
              <template #default="{ row }">
                <span class="cell-main">{{ row.dictLabel }}</span>
              </template>
            </el-table-column>

            <el-table-column label="启用" width="90" align="center">
              <template #default="{ row }">
                <el-switch
                  :model-value="row.enabled === 1"
                  @change="(val) => toggleEnabled(row, val as boolean)"
                  v-hasPermi="['saas:customer:setting:update']"
                />
              </template>
            </el-table-column>

            <el-table-column label="操作" width="150" align="center" fixed="right">
              <template #default="{ row }">
                <el-button
                  link
                  type="primary"
                  @click="openForm(row)"
                  v-hasPermi="['saas:customer:setting:update']"
                >
                  编辑
                </el-button>
                <el-button
                  link
                  type="danger"
                  @click="handleDelete(row)"
                  v-hasPermi="['saas:customer:setting:delete']"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>

            <template #empty>
<TableEmptyState>
              <el-empty :description="`「${currentGroup?.dictLabel || ''}」还没有选项`" />
            </TableEmptyState>
</template>
          </el-table>
        </el-col>
      </el-row>
    </ContentWrap>

    <!-- 新增 / 编辑选项 -->
    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑选项' : '新增选项'"
      width="440px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属分类">
          <el-tag effect="plain" round>{{ currentGroup?.dictLabel }}</el-tag>
        </el-form-item>
        <el-form-item label="选项名称" prop="dictLabel">
          <el-input v-model="form.dictLabel" maxlength="64" placeholder="如：别墅" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
          <span class="form-hint">停用后不出现在客户表单下拉里</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import {
  createCustomerSetting,
  deleteCustomerSetting,
  getCustomerSettingGroups,
  updateCustomerSetting,
  updateCustomerSettingSort,
  type CustomerSettingDictVO,
  type CustomerSettingGroupVO
} from '@/api/saas/customer'

defineOptions({ name: 'SaasCustomerSetting' })

useTitle('客户设置')

const message = useMessage()

const loading = ref(false)
const groups = ref<CustomerSettingGroupVO[]>([])
const activeKey = ref('')

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref()
const form = reactive<CustomerSettingDictVO>({
  id: undefined,
  dictKey: '',
  dictLabel: '',
  enabled: 1
})

const rules = {
  dictLabel: [{ required: true, message: '选项名称不能为空', trigger: 'blur' }]
}

const currentGroup = computed(() => groups.value.find((g) => g.dictKey === activeKey.value))
const options = computed(() => currentGroup.value?.options || [])

/**
 * 拉全部 6 组
 *
 * 一次性拉 groups 而不是「先拉分类再按需拉选项」：
 * 左侧 tab 上要显示每组的选项数量，按需拉就拿不到数量，
 * 切一次 tab 打一次接口反而更慢。
 */
const getGroups = async () => {
  loading.value = true
  try {
    groups.value = (await getCustomerSettingGroups()) || []
    // 首次进入默认停在第一组；刷新时保留当前选中，避免编辑完跳回客户等级
    if (!activeKey.value && groups.value.length > 0) {
      activeKey.value = groups.value[0].dictKey
    }
  } finally {
    loading.value = false
  }
}

const openForm = (row?: CustomerSettingDictVO) => {
  form.id = row?.id
  form.dictKey = row?.dictKey || activeKey.value
  form.dictLabel = row?.dictLabel || ''
  form.enabled = row?.enabled ?? 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

const submitForm = async () => {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const data: CustomerSettingDictVO = {
      id: form.id,
      dictKey: form.dictKey,
      dictLabel: form.dictLabel,
      enabled: form.enabled
    }
    if (form.id) {
      await updateCustomerSetting(data)
      message.success('选项已更新')
    } else {
      await createCustomerSetting(data)
      message.success('选项已新增')
    }
    dialogVisible.value = false
    getGroups()
  } finally {
    submitting.value = false
  }
}

const toggleEnabled = async (row: CustomerSettingDictVO, enabled: boolean) => {
  await updateCustomerSetting({ ...row, enabled: enabled ? 1 : 0 })
  message.success(enabled ? '已启用' : '已停用')
  getGroups()
}

/**
 * 上下移：交换两行后把整组重排 sort 一次性提交
 *
 * 只提交这两行的话，历史 sort 有重复时第三行仍会卡在中间，顺序看起来还是乱的。
 */
const move = async (index: number, offset: number) => {
  const target = index + offset
  if (!currentGroup.value || target < 0 || target >= options.value.length) return
  const next = [...options.value]
  const current = next[index]
  next[index] = next[target]
  next[target] = current
  currentGroup.value.options = next
  await updateCustomerSettingSort(next.map((item, i) => ({ id: item.id as number, sort: i + 1 })))
  message.success('顺序已保存')
}

const handleDelete = async (row: CustomerSettingDictVO) => {
  await message.delConfirm(
    `确定删除「${row.dictLabel}」吗？已填在客户上的历史值不会被清空，但新客户表单里不再可选。`
  )
  await deleteCustomerSetting(row.id as number)
  message.success('已删除')
  getGroups()
}

onMounted(getGroups)
</script>

<style lang="scss" scoped>
.setting-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ============ 左侧分类 ============ */
.group-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  border-right: 1px solid var(--border-base, var(--color-palette-eef0f5));
  padding-right: 12px;
}

.group-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 12px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.15s ease;

  &:hover {
    background: var(--surface-subtle);
  }

  &.is-active {
    background: rgba(33, 87, 172, 0.08);
    color: var(--accent-text);
    font-weight: 600;
  }
}

.group-label {
  font-size: 14px;
}

.group-count {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-variant-numeric: tabular-nums;
}

/* ============ 右侧 ============ */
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

.form-hint {
  margin-left: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
