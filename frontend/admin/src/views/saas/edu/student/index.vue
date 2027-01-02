<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as StudentApi from '@/api/saas/edu/student'

defineOptions({ name: 'EduStudent' })

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const query = reactive({
  pageNo: 1,
  pageSize: 10,
  name: '',
  phone: '',
  status: undefined as number | undefined
})

const dialogVisible = ref(false)
const form = reactive<any>({
  id: undefined,
  name: '',
  phone: '',
  gender: 0,
  source: '',
  company: '',
  position: '',
  level: 1,
  totalHours: 0,
  consumedHours: 0,
  status: 1,
  remark: ''
})

const statusText = (v: number) => ({ 0: '潜在', 1: '在读', 2: '结业', 3: '流失' }[v] || '-')
const statusType = (v: number) => ({ 0: 'info', 1: 'success', 2: 'primary', 3: 'danger' }[v] || 'info')

async function load() {
  loading.value = true
  try {
    const data: any = await StudentApi.getStudentPage(query)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.name = ''
  query.phone = ''
  query.status = undefined
  query.pageNo = 1
  load()
}

function openCreate() {
  Object.assign(form, {
    id: undefined,
    name: '',
    phone: '',
    gender: 0,
    source: '',
    company: '',
    position: '',
    level: 1,
    totalHours: 0,
    consumedHours: 0,
    status: 1,
    remark: ''
  })
  dialogVisible.value = true
}

async function openEdit(row: any) {
  const data: any = await StudentApi.getStudent(row.id)
  Object.assign(form, data)
  dialogVisible.value = true
}

async function submit() {
  if (!form.name) {
    ElMessage.warning('请填写姓名')
    return
  }
  if (form.id) {
    await StudentApi.updateStudent({ ...form })
    ElMessage.success('已更新')
  } else {
    await StudentApi.createStudent({ ...form })
    ElMessage.success('已创建')
  }
  dialogVisible.value = false
  load()
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确定删除学员「${row.name}」？`, '提示', { type: 'warning' })
  await StudentApi.deleteStudent(row.id)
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
          <span class="title">学员管理</span>
          <el-button type="primary" v-hasPermi="['saas:edu-student:create']" @click="openCreate">新增学员</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search">
        <el-form-item label="姓名">
          <el-input v-model="query.name" placeholder="模糊搜索" clearable style="width: 150px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="query.phone" placeholder="模糊搜索" clearable style="width: 150px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="潜在" :value="0" />
            <el-option label="在读" :value="1" />
            <el-option label="结业" :value="2" />
            <el-option label="流失" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" border stripe size="small">
        <el-table-column prop="name" label="姓名" width="110" />
        <el-table-column prop="phone" label="手机号" width="130" />
        <el-table-column prop="source" label="来源" width="100" />
        <el-table-column prop="company" label="公司" min-width="140" show-overflow-tooltip />
        <el-table-column label="课时（已用/累计）" width="140" align="center">
          <template #default="{ row }">{{ row.consumedHours || 0 }} / {{ row.totalHours || 0 }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" v-hasPermi="['saas:edu-student:update']" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" v-hasPermi="['saas:edu-student:delete']" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑学员' : '新增学员'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="姓名" required>
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item label="性别">
          <el-radio-group v-model="form.gender">
            <el-radio :value="0">未知</el-radio>
            <el-radio :value="1">男</el-radio>
            <el-radio :value="2">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="来源">
          <el-input v-model="form.source" placeholder="转介绍 / 线上 / 门店" />
        </el-form-item>
        <el-form-item label="公司">
          <el-input v-model="form.company" />
        </el-form-item>
        <el-form-item label="职位">
          <el-input v-model="form.position" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="潜在" :value="0" />
            <el-option label="在读" :value="1" />
            <el-option label="结业" :value="2" />
            <el-option label="流失" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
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
