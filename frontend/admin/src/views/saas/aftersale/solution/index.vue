<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="config-page">
    <ContentWrap>
      <div class="toolbar">
        <div>
          <div class="title">解决方式</div>
          <div class="desc">工单完成时必选：上门维修 / 更换配件 / 远程处理… 用于统计「哪类问题最费工」。</div>
        </div>
        <el-button type="primary" plain @click="openForm()" v-hasPermi="['saas:aftersale:solution']">
          <Icon icon="ep:plus" class="mr-5px" /> 新增解决方式
        </el-button>
      </div>
    </ContentWrap>

    <ContentWrap>
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="名称" prop="name" min-width="180" />
        <el-table-column label="排序" prop="sort" width="100" align="center" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'" effect="light" round>
              {{ row.status === 0 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template #default="{ row }">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm(row)" v-hasPermi="['saas:aftersale:solution']">
              编辑
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['saas:aftersale:solution']">
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </ContentWrap>

    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑解决方式' : '新增解决方式'"
      width="420px"
      append-to-body
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="70px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" maxlength="32" placeholder="例如：清洗保养" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" :max="999" :controls="false" class="!w-full" />
          <div class="tip">数字越小越靠前。</div>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="0">启用</el-radio>
            <el-radio :value="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getSolutionList, createSolution, updateSolution, deleteSolution } from '@/api/saas/aftersale'

defineOptions({ name: 'SaasAftersaleSolution' })

useTitle('解决方式')

const message = useMessage()
const loading = ref(true)
const saving = ref(false)
const list = ref<any[]>([])
const dialogVisible = ref(false)
const formRef = ref<FormInstance>()
const form = ref<any>({ id: undefined, name: '', sort: 0, status: 0 })

const rules: FormRules = {
  name: [{ required: true, message: '名称不能为空', trigger: 'blur' }]
}

const getList = async () => {
  loading.value = true
  try {
    list.value = (await getSolutionList()) || []
  } finally {
    loading.value = false
  }
}

const openForm = (row?: any) => {
  form.value = row
    ? { id: row.id, name: row.name, sort: row.sort ?? 0, status: row.status ?? 0 }
    : { id: undefined, name: '', sort: 0, status: 0 }
  dialogVisible.value = true
}

const submit = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    if (form.value.id) {
      await updateSolution(form.value)
      message.success('已更新')
    } else {
      await createSolution(form.value)
      message.success('已新增')
    }
    dialogVisible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除解决方式「${row.name}」吗？已被工单使用的只能停用，不能删除。`)
  await deleteSolution(row.id)
  message.success('删除成功')
  await getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.config-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;

  .title {
    font-size: 16px;
    font-weight: 600;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  .desc {
    margin-top: 4px;
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.4;
}
</style>
