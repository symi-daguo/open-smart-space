<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as CourseApi from '@/api/saas/edu/course'

defineOptions({ name: 'EduCourse' })

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const query = reactive({ pageNo: 1, pageSize: 10, name: '', status: undefined as number | undefined })

const dialogVisible = ref(false)
const formRef = ref()
const form = reactive<any>({
  id: undefined,
  name: '',
  category: '',
  level: 1,
  status: 1,
  sort: 0,
  price: 0,
  durationHours: 0,
  summary: ''
})

const levelText = (v: number) => ({ 1: '入门', 2: '进阶', 3: '高级' }[v] || '-')
const statusText = (v: number) => ({ 0: '草稿', 1: '上架', 2: '下架' }[v] || '-')
const statusType = (v: number) => ({ 0: 'info', 1: 'success', 2: 'warning' }[v] || 'info')

async function load() {
  loading.value = true
  try {
    const data: any = await CourseApi.getCoursePage(query)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.name = ''
  query.status = undefined
  query.pageNo = 1
  load()
}

function openCreate() {
  Object.assign(form, {
    id: undefined,
    name: '',
    category: '',
    level: 1,
    status: 1,
    sort: 0,
    price: 0,
    durationHours: 0,
    summary: ''
  })
  dialogVisible.value = true
}

async function openEdit(row: any) {
  const data: any = await CourseApi.getCourse(row.id)
  Object.assign(form, data)
  dialogVisible.value = true
}

async function submit() {
  if (!form.name) {
    ElMessage.warning('请填写课程名称')
    return
  }
  if (form.id) {
    await CourseApi.updateCourse({ ...form })
    ElMessage.success('已更新')
  } else {
    await CourseApi.createCourse({ ...form })
    ElMessage.success('已创建')
  }
  dialogVisible.value = false
  load()
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确定删除课程「${row.name}」？`, '提示', { type: 'warning' })
  await CourseApi.deleteCourse(row.id)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<template>
  <div class="edu-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <span class="title">课程管理</span>
          <el-button type="primary" v-hasPermi="['saas:edu-course:create']" @click="openCreate">新增课程</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search">
        <el-form-item label="课程名称">
          <el-input v-model="query.name" placeholder="模糊搜索" clearable style="width: 180px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="草稿" :value="0" />
            <el-option label="上架" :value="1" />
            <el-option label="下架" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" border stripe size="small">
        <el-table-column prop="name" label="课程名称" min-width="180" show-overflow-tooltip />
        <el-table-column prop="category" label="分类" width="120" />
        <el-table-column label="难度" width="80" align="center">
          <template #default="{ row }">{{ levelText(row.level) }}</template>
        </el-table-column>
        <el-table-column prop="durationHours" label="课时" width="80" align="center" />
        <el-table-column prop="price" label="价格" width="100" align="right" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" v-hasPermi="['saas:edu-course:update']" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" v-hasPermi="['saas:edu-course:delete']" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        layout="total, sizes, prev, pager, next"
        class="pager"
        @change="load"
      />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑课程' : '新增课程'" width="560px">
      <el-form ref="formRef" :model="form" label-width="90px">
        <el-form-item label="课程名称" required>
          <el-input v-model="form.name" placeholder="如：智能家居方案设计实战" />
        </el-form-item>
        <el-form-item label="分类">
          <el-input v-model="form.category" placeholder="如：方案设计" />
        </el-form-item>
        <el-form-item label="难度">
          <el-select v-model="form.level" style="width: 100%">
            <el-option label="入门" :value="1" />
            <el-option label="进阶" :value="2" />
            <el-option label="高级" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="总课时">
          <el-input-number v-model="form.durationHours" :min="0" :precision="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="标准价">
          <el-input-number v-model="form.price" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="草稿" :value="0" />
            <el-option label="上架" :value="1" />
            <el-option label="下架" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="form.summary" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 页面级内边距交给 AppView 的 --app-content-padding 统一提供，避免与其他页面叠加成 36px */
.hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.title {
  font-size: 16px;
  font-weight: 600;
}
.search {
  margin-bottom: 8px;
}
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
