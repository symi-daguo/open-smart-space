<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="delivery-page">
    <div class="stat-grid">
      <div class="stat-card"><div class="stat-label">清单总数</div><div class="stat-value">{{ stats.total || 0 }}</div></div>
      <div class="stat-card"><div class="stat-label">已完成</div><div class="stat-value">{{ stats.done || 0 }}</div></div>
      <div class="stat-card"><div class="stat-label">待完成</div><div class="stat-value">{{ stats.pending || 0 }}</div></div>
      <div class="stat-card warn"><div class="stat-label">已逾期</div><div class="stat-value">{{ stats.overdue || 0 }}</div></div>
    </div>
    <ContentWrap>
      <el-form :inline="true" :model="query" label-width="70px">
        <el-form-item label="阶段">
          <el-select v-model="query.phase" placeholder="全部" clearable class="!w-150px" @change="load">
            <el-option v-for="(v, k) in PHASES" :key="k" :label="v" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable class="!w-130px" @change="load">
            <el-option label="待完成" :value="0" />
            <el-option label="已完成" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="清单标题 / 项目名称" clearable class="!w-220px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item>
          <el-button @click="load">查询</el-button>
          <el-button type="primary" @click="openForm()"><Icon icon="ep:plus" class="mr-5px" /> 新增清单</el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="loading" :data="list" class="mt-15px" row-key="id">
        <el-table-column label="阶段" width="110">
          <template #default="{ row }"><el-tag effect="plain">{{ PHASES[row.phase] || '-' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="title" label="清单标题" min-width="180" />
        <el-table-column prop="projectName" label="项目" min-width="150" />
        <el-table-column prop="result" label="验收结论" min-width="180" show-overflow-tooltip />
        <el-table-column prop="fileUrls" label="交付资料" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'warning'">{{ row.status === 1 ? '已完成' : '待完成' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="dueDate" label="截止时间" min-width="160" />
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm(row)">编辑</el-button>
            <el-button v-if="row.status === 0" link type="success" @click="handleComplete(row)">完成</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </ContentWrap>

    <el-dialog v-model="dialog" title="交付清单" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="阶段">
          <el-select v-model="form.phase" class="w-full">
            <el-option v-for="(v, k) in PHASES" :key="k" :label="v" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="清单标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="项目名称"><el-input v-model="form.projectName" placeholder="填写项目名称，便于交付资料检索" /></el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker v-model="form.dueDate" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" class="w-full" />
        </el-form-item>
        <el-form-item label="验收结论"><el-input v-model="form.result" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="交付资料"><el-input v-model="form.fileUrls" type="textarea" :rows="2" placeholder="图纸 / 验收单 / 说明书链接，每行一个" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { completeDelivery, deleteDelivery, getDeliveryPage, getDeliveryStats, saveDelivery } from '@/api/saas/project/delivery'

defineOptions({ name: 'SaasProjectDelivery' })
const message = useMessage()
const route = useRoute()
const PHASES: Record<number, string> = { 1: '水电交底', 2: '调试', 3: '验收', 4: '交付资料' }
const query = reactive<any>({
  phase: undefined,
  status: undefined,
  keyword: '',
  projectId: route.query.projectId ? String(route.query.projectId) : undefined
})
const list = ref<any[]>([])
const loading = ref(false)
const stats = reactive<any>({})
const dialog = ref(false)
const form = reactive<any>({ id: undefined, phase: 1, title: '', projectName: '', dueDate: undefined, result: '', fileUrls: '', remark: '' })

const load = async () => {
  loading.value = true
  try {
    const [page, st]: any[] = await Promise.all([
      getDeliveryPage({ pageNo: 1, pageSize: 100, ...query }),
      getDeliveryStats(query.projectId)
    ])
    list.value = page?.list || []
    Object.assign(stats, st || {})
  } finally { loading.value = false }
}

const openForm = (row?: any) => {
  Object.assign(form, { id: undefined, phase: 1, title: '', projectName: '', dueDate: undefined, result: '', fileUrls: '', remark: '' }, row || {})
  dialog.value = true
}

const submitForm = async () => {
  if (!form.title?.trim()) { message.warning('请填写清单标题'); return }
  await saveDelivery({ ...form })
  message.success('已保存')
  dialog.value = false
  await load()
}

const handleComplete = async (row: any) => {
  await message.confirm(`确认完成「${row.title}」？`)
  await completeDelivery(row.id)
  message.success('已完成')
  await load()
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确认删除「${row.title}」？`)
  await deleteDelivery(row.id)
  message.success('已删除')
  await load()
}

onMounted(load)
</script>

<style scoped>
.stat-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-bottom: 12px; }
.stat-card { background: var(--color-palette-ffffff); border: 1px solid var(--color-palette-e5e7eb); border-radius: 8px; padding: 14px 16px; }
.stat-label { color: var(--color-palette-6b7280); font-size: 12px; }
.stat-value { font-size: 24px; font-weight: 600; margin-top: 6px; color: var(--color-palette-111827); }
.stat-card.warn .stat-value { color: var(--color-palette-d97706); }
</style>
