<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
/**
 * 教务 · 排课
 *
 * 一次课 = 班级 + 日期 + 时段 + 讲师。讲师留空时后端自动继承班级主讲讲师，
 * 所以前端不强制选讲师；但一旦继承出讲师，后端会做时段冲突检测，
 * 冲突时返回「该讲师在此时间段已有其他课程」。
 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as ScheduleApi from '@/api/saas/edu/schedule'
import * as ClassApi from '@/api/saas/edu/clazz'
import * as TeacherApi from '@/api/saas/edu/teacher'

defineOptions({ name: 'EduSchedule' })

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const classes = ref<any[]>([])
const teachers = ref<any[]>([])

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  classId: undefined as number | undefined,
  teacherId: undefined as number | undefined,
  status: undefined as number | undefined,
  dateFrom: '',
  dateTo: ''
})

const dialogVisible = ref(false)
const form = reactive<any>({
  id: undefined,
  classId: undefined,
  lessonDate: '',
  startTime: '09:00',
  endTime: '11:30',
  teacherId: undefined,
  classroom: '',
  topic: '',
  status: 0,
  remark: ''
})

const statusText = (v: number) => ({ 0: '待上', 1: '已上', 2: '已取消' }[v] ?? '-')
const statusType = (v: number) => (({ 0: 'info', 1: 'success', 2: 'danger' }[v] ?? 'info') as any)

async function loadOptions() {
  const [classList, teacherList]: any[] = await Promise.all([
    ClassApi.getClassList(),
    TeacherApi.getTeacherList()
  ])
  classes.value = classList || []
  teachers.value = teacherList || []
}

async function load() {
  loading.value = true
  try {
    const data: any = await ScheduleApi.getSchedulePage(query)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  Object.assign(query, {
    classId: undefined,
    teacherId: undefined,
    status: undefined,
    dateFrom: '',
    dateTo: '',
    pageNo: 1
  })
  load()
}

function openCreate() {
  if (!classes.value.length) {
    ElMessage.warning('请先在「班级排期」里建班级')
    return
  }
  Object.assign(form, {
    id: undefined,
    classId: classes.value[0]?.id,
    lessonDate: '',
    startTime: '09:00',
    endTime: '11:30',
    teacherId: undefined,
    classroom: '',
    topic: '',
    status: 0,
    remark: ''
  })
  dialogVisible.value = true
}

async function openEdit(row: any) {
  const data: any = await ScheduleApi.getSchedule(row.id)
  Object.assign(form, data)
  dialogVisible.value = true
}

async function submit() {
  if (!form.classId || !form.lessonDate || !form.startTime || !form.endTime) {
    ElMessage.warning('班级、日期、起止时间必填')
    return
  }
  if (form.startTime >= form.endTime) {
    ElMessage.warning('结束时间必须晚于开始时间')
    return
  }
  try {
    if (form.id) {
      await ScheduleApi.updateSchedule({ ...form })
      ElMessage.success('已更新')
    } else {
      await ScheduleApi.createSchedule({ ...form })
      ElMessage.success('已排课')
    }
    dialogVisible.value = false
    load()
  } catch (e: any) {
    // 冲突类错误由后端返回具体原因（讲师冲突 / 教室占用），直接展示给排课的人
    ElMessage.error(e?.msg || '保存失败')
  }
}

async function remove(row: any) {
  await ElMessageBox.confirm(
    `确定删除 ${row.lessonDate} ${row.startTime}-${row.endTime} 这节课？`,
    '提示',
    { type: 'warning' }
  )
  await ScheduleApi.deleteSchedule(row.id)
  ElMessage.success('已删除')
  load()
}

onMounted(async () => {
  await loadOptions()
  await load()
})
</script>

<template>
  <div class="edu-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <span class="title">排课</span>
          <el-button type="primary" v-hasPermi="['saas:edu-schedule:create']" @click="openCreate">新增课次</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search">
        <el-form-item label="班级">
          <el-select v-model="query.classId" placeholder="全部" clearable style="width: 180px">
            <el-option v-for="c in classes" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="讲师">
          <el-select v-model="query.teacherId" placeholder="全部" clearable style="width: 140px">
            <el-option v-for="t in teachers" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期">
          <el-date-picker
            v-model="query.dateFrom"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="起"
            style="width: 140px"
          />
          <span class="dash">~</span>
          <el-date-picker
            v-model="query.dateTo"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="止"
            style="width: 140px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" border stripe size="small">
        <el-table-column prop="lessonDate" label="日期" width="120" />
        <el-table-column label="时间" width="130" align="center">
          <template #default="{ row }">{{ row.startTime }} - {{ row.endTime }}</template>
        </el-table-column>
        <el-table-column prop="className" label="班级" min-width="150" show-overflow-tooltip />
        <el-table-column prop="teacherName" label="讲师" width="100">
          <template #default="{ row }">{{ row.teacherName || '-' }}</template>
        </el-table-column>
        <el-table-column prop="classroom" label="教室" width="100">
          <template #default="{ row }">{{ row.classroom || '-' }}</template>
        </el-table-column>
        <el-table-column prop="topic" label="主题" min-width="160" show-overflow-tooltip />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" v-hasPermi="['saas:edu-schedule:update']" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" v-hasPermi="['saas:edu-schedule:delete']" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑课次' : '新增课次'" width="560px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="班级" required>
          <el-select v-model="form.classId" style="width: 100%">
            <el-option v-for="c in classes" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="上课日期" required>
          <el-date-picker
            v-model="form.lessonDate"
            type="date"
            value-format="YYYY-MM-DD"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="时间" required>
          <el-time-picker
            v-model="form.startTime"
            format="HH:mm"
            value-format="HH:mm"
            placeholder="开始"
            style="width: 46%"
          />
          <span class="dash">~</span>
          <el-time-picker
            v-model="form.endTime"
            format="HH:mm"
            value-format="HH:mm"
            placeholder="结束"
            style="width: 46%"
          />
        </el-form-item>
        <el-form-item label="讲师">
          <el-select v-model="form.teacherId" placeholder="留空则继承班级主讲" clearable style="width: 100%">
            <el-option v-for="t in teachers" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="教室">
          <el-input v-model="form.classroom" placeholder="如 A301" />
        </el-form-item>
        <el-form-item label="本节主题">
          <el-input v-model="form.topic" placeholder="如 方案点位图实操" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="待上" :value="0" />
            <el-option label="已上" :value="1" />
            <el-option label="已取消" :value="2" />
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
.dash {
  display: inline-block;
  margin: 0 6px;
  color: var(--el-text-color-secondary);
}
</style>
