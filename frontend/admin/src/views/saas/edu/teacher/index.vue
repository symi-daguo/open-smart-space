<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as TeacherApi from '@/api/saas/edu/teacher'

defineOptions({ name: 'EduTeacher' })

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const query = reactive({ pageNo: 1, pageSize: 10, name: '', status: undefined as number | undefined })

const dialogVisible = ref(false)
const form = reactive<any>({
  id: undefined,
  name: '',
  phone: '',
  title: '',
  expertise: '',
  intro: '',
  hourlyRate: 0,
  status: 1,
  sort: 0
})

async function load() {
  loading.value = true
  try {
    const data: any = await TeacherApi.getTeacherPage(query)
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
    phone: '',
    title: '',
    expertise: '',
    intro: '',
    hourlyRate: 0,
    status: 1,
    sort: 0
  })
  dialogVisible.value = true
}

async function openEdit(row: any) {
  const data: any = await TeacherApi.getTeacher(row.id)
  Object.assign(form, data)
  dialogVisible.value = true
}

async function submit() {
  if (!form.name) {
    ElMessage.warning('请填写讲师姓名')
    return
  }
  if (form.id) {
    await TeacherApi.updateTeacher({ ...form })
    ElMessage.success('已更新')
  } else {
    await TeacherApi.createTeacher({ ...form })
    ElMessage.success('已创建')
  }
  dialogVisible.value = false
  load()
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确定删除讲师「${row.name}」？`, '提示', { type: 'warning' })
  await TeacherApi.deleteTeacher(row.id)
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
          <span class="title">讲师管理</span>
          <el-button type="primary" v-hasPermi="['saas:edu-teacher:create']" @click="openCreate">新增讲师</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search">
        <el-form-item label="姓名">
          <el-input v-model="query.name" placeholder="模糊搜索" clearable style="width: 160px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" border stripe size="small">
        <el-table-column prop="name" label="姓名" width="110" />
        <el-table-column prop="title" label="头衔" width="150" show-overflow-tooltip />
        <el-table-column prop="expertise" label="擅长领域" min-width="180" show-overflow-tooltip />
        <el-table-column prop="phone" label="电话" width="130" />
        <el-table-column prop="hourlyRate" label="课时费" width="100" align="right" />
        <el-table-column prop="totalHours" label="累计课时" width="100" align="center" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" v-hasPermi="['saas:edu-teacher:update']" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" v-hasPermi="['saas:edu-teacher:delete']" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑讲师' : '新增讲师'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="姓名" required>
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="头衔">
          <el-input v-model="form.title" placeholder="如：首席方案导师" />
        </el-form-item>
        <el-form-item label="擅长领域">
          <el-input v-model="form.expertise" placeholder="逗号分隔，如：方案设计,点位规划" />
        </el-form-item>
        <el-form-item label="电话">
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item label="课时费">
          <el-input-number v-model="form.hourlyRate" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="form.intro" type="textarea" :rows="3" />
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
