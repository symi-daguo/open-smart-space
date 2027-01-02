<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as ClassApi from '@/api/saas/edu/clazz'
import * as CourseApi from '@/api/saas/edu/course'
import * as TeacherApi from '@/api/saas/edu/teacher'

defineOptions({ name: 'EduClass' })

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const courses = ref<any[]>([])
const teachers = ref<any[]>([])
const query = reactive({
  pageNo: 1,
  pageSize: 10,
  name: '',
  courseId: undefined as number | undefined,
  status: undefined as number | undefined
})

const dialogVisible = ref(false)
const form = reactive<any>({
  id: undefined,
  name: '',
  courseId: undefined,
  teacherId: undefined,
  startDate: '',
  endDate: '',
  classroom: '',
  capacity: 20,
  fee: 0,
  status: 1,
  remark: ''
})

const statusText = (v: number) =>
  ({ 0: '未开', 1: '招生中', 2: '已满', 3: '进行中', 4: '已结课' }[v] || '-')
const statusType = (v: number) =>
  ({ 0: 'info', 1: 'success', 2: 'warning', 3: 'primary', 4: '' }[v] || 'info')

async function loadCourses() {
  const data: any = await CourseApi.getCourseList()
  courses.value = data || []
}

async function loadTeachers() {
  // 讲师接口失败只让「主讲讲师」列显示 -，不能连带班级列表一起白屏
  try {
    // 用分页接口而不是 /list：/list 只返回 status=1 的讲师，
    // 讲师停用后他带过的班级「主讲讲师」列会全部变成 "-"，读起来像没排讲师
    const data: any = await TeacherApi.getTeacherPage({ pageNo: 1, pageSize: 200 })
    teachers.value = data?.list || []
  } catch {
    teachers.value = []
  }
}

/** 列表里没有 teacherName，用已加载的讲师列表反查，避免再让后端加字段 */
function teacherName(id?: number) {
  if (!id) return '-'
  return teachers.value.find((t: any) => t.id === id)?.name || '-'
}

async function load() {
  loading.value = true
  try {
    const data: any = await ClassApi.getClassPage(query)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.name = ''
  query.courseId = undefined
  query.status = undefined
  query.pageNo = 1
  load()
}

function openCreate() {
  Object.assign(form, {
    id: undefined,
    name: '',
    courseId: undefined,
    teacherId: undefined,
    startDate: '',
    endDate: '',
    classroom: '',
    capacity: 20,
    fee: 0,
    status: 1,
    remark: ''
  })
  dialogVisible.value = true
}

async function openEdit(row: any) {
  const data: any = await ClassApi.getClass(row.id)
  Object.assign(form, data)
  dialogVisible.value = true
}

async function submit() {
  if (!form.name || !form.courseId) {
    ElMessage.warning('班级名称与课程必填')
    return
  }
  if (form.id) {
    await ClassApi.updateClass({ ...form })
    ElMessage.success('已更新')
  } else {
    await ClassApi.createClass({ ...form })
    ElMessage.success('已创建')
  }
  dialogVisible.value = false
  load()
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确定删除班级「${row.name}」？`, '提示', { type: 'warning' })
  await ClassApi.deleteClass(row.id)
  ElMessage.success('已删除')
  load()
}

onMounted(async () => {
  await loadCourses()
  await loadTeachers()
  await load()
})
</script>

<template>
  <div class="edu-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <span class="title">班级与排期</span>
          <el-button type="primary" v-hasPermi="['saas:edu-class:create']" @click="openCreate">新增班级</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search">
        <el-form-item label="班级名称">
          <el-input v-model="query.name" placeholder="模糊搜索" clearable style="width: 160px" @keyup.enter="load" />
        </el-form-item>
        <el-form-item label="课程">
          <el-select v-model="query.courseId" placeholder="全部" clearable style="width: 180px">
            <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" border stripe size="small">
        <el-table-column prop="name" label="班级" min-width="160" show-overflow-tooltip />
        <el-table-column prop="courseName" label="课程" min-width="160" show-overflow-tooltip />
        <el-table-column label="主讲讲师" width="130" show-overflow-tooltip>
          <template #default="{ row }">{{ teacherName(row.teacherId) }}</template>
        </el-table-column>
        <el-table-column prop="classroom" label="教室" width="100" />
        <el-table-column label="日期" width="190" align="center">
          <template #default="{ row }">{{ row.startDate || '-' }} ~ {{ row.endDate || '-' }}</template>
        </el-table-column>
        <el-table-column label="名额（已报/上限）" width="140" align="center">
          <template #default="{ row }">
            <span :class="{ full: row.capacity > 0 && row.enrolled >= row.capacity }">
              {{ row.enrolled || 0 }} / {{ row.capacity > 0 ? row.capacity : '不限' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="fee" label="学费" width="100" align="right" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" v-hasPermi="['saas:edu-class:update']" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" v-hasPermi="['saas:edu-class:delete']" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑班级' : '新增班级'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="班级名称" required>
          <el-input v-model="form.name" placeholder="如：11 月方案设计周末班" />
        </el-form-item>
        <el-form-item label="课程" required>
          <el-select v-model="form.courseId" style="width: 100%">
            <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="主讲讲师">
          <el-select v-model="form.teacherId" clearable placeholder="可选，留空表示未定" style="width: 100%">
            <el-option v-for="t in teachers" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="开班日期">
          <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结班日期">
          <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="教室">
          <el-input v-model="form.classroom" />
        </el-form-item>
        <el-form-item label="名额上限">
          <el-input-number v-model="form.capacity" :min="0" style="width: 100%" />
          <span class="hint">0 表示不限</span>
        </el-form-item>
        <el-form-item label="学费">
          <el-input-number v-model="form.fee" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="未开" :value="0" />
            <el-option label="招生中" :value="1" />
            <el-option label="已满" :value="2" />
            <el-option label="进行中" :value="3" />
            <el-option label="已结课" :value="4" />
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
.full {
  color: var(--el-color-danger);
  font-weight: 600;
}
.hint {
  margin-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
