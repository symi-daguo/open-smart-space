<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
/**
 * 教务 · 考勤
 *
 * 按「班级 → 课次」定位到一节课，再拉这节课的名单。
 * 名单来源是该班级「报名审核通过」的学员，由后端按课次生成，可重复点不会插重复行。
 *
 * 状态改在本地，点「保存」一次性批量提交 —— 30 人的班逐条调接口是 30 次往返。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import * as AttendanceApi from '@/api/saas/edu/attendance'
import * as ScheduleApi from '@/api/saas/edu/schedule'
import * as ClassApi from '@/api/saas/edu/clazz'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'EduAttendance' })

const classes = ref<any[]>([])
const schedules = ref<any[]>([])
const rows = ref<any[]>([])
const loading = ref(false)
const saving = ref(false)

const picked = reactive({
  classId: undefined as number | undefined,
  scheduleId: undefined as number | undefined
})

const statusOptions = [
  { label: '未到', value: 0 },
  { label: '到场', value: 1 },
  { label: '迟到', value: 2 },
  { label: '请假', value: 3 }
]
const statusText = (v: number) => statusOptions.find((s) => s.value === v)?.label || '-'
const statusType = (v: number) =>
  (({ 0: 'info', 1: 'success', 2: 'warning', 3: 'danger' }[v] ?? 'info') as any)

const hasSchedule = computed(() => !!picked.scheduleId)
const summary = computed(() => {
  const s = { 0: 0, 1: 0, 2: 0, 3: 0 }
  rows.value.forEach((r) => (s[r.status as 0] = (s[r.status as 0] || 0) + 1))
  return s
})

async function loadClasses() {
  const data: any = await ClassApi.getClassList()
  classes.value = data || []
}

async function onClassChange() {
  picked.scheduleId = undefined
  rows.value = []
  schedules.value = []
  if (!picked.classId) return
  const data: any = await ScheduleApi.getScheduleListByClass(picked.classId)
  schedules.value = data || []
}

async function loadRoster() {
  if (!picked.scheduleId) {
    rows.value = []
    return
  }
  loading.value = true
  try {
    const data: any = await AttendanceApi.getAttendanceListBySchedule(picked.scheduleId)
    rows.value = data || []
  } finally {
    loading.value = false
  }
}

async function generate() {
  if (!picked.scheduleId) {
    ElMessage.warning('请先选课次')
    return
  }
  const added: any = await AttendanceApi.generateAttendance(picked.scheduleId)
  // 0 条有两种完全不同的原因，原来统一提示「名单已齐」，会把「报名还没审核通过」误报成已齐
  if (added > 0) {
    ElMessage.success(`新增 ${added} 条考勤记录`)
  } else if (rows.value.length > 0) {
    ElMessage.info('名单已齐，没有新增')
  } else {
    ElMessage.warning('没有可生成名单的报名：请先到「报名管理」审核通过')
  }
  await loadRoster()
}

function markAll(status: number) {
  rows.value.forEach((r) => (r.status = status))
  ElMessage.info(`已把全部 ${rows.value.length} 人标为「${statusText(status)}」，记得点保存`)
}

async function save() {
  const items = rows.value.map((r) => ({ id: r.id, status: r.status, remark: r.remark }))
  if (!items.length) return
  saving.value = true
  try {
    await AttendanceApi.markAttendance(items)
    ElMessage.success('已保存')
    await loadRoster()
  } finally {
    saving.value = false
  }
}

onMounted(loadClasses)
</script>

<template>
  <div class="edu-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <span class="title">考勤</span>
          <div>
            <el-button :disabled="!rows.length" v-hasPermi="['saas:edu-attendance:update']" @click="markAll(1)">全部到场</el-button>
            <el-button type="primary" :loading="saving" :disabled="!rows.length" v-hasPermi="['saas:edu-attendance:update']" @click="save">
              保存
            </el-button>
          </div>
        </div>
      </template>

      <el-form :inline="true" class="search">
        <el-form-item label="班级">
          <el-select
            v-model="picked.classId"
            placeholder="选择班级"
            clearable
            style="width: 220px"
            @change="onClassChange"
          >
            <el-option v-for="c in classes" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="课次">
          <el-select
            v-model="picked.scheduleId"
            placeholder="选择课次"
            clearable
            style="width: 320px"
            :disabled="!picked.classId"
            @change="loadRoster"
          >
            <el-option
              v-for="s in schedules"
              :key="s.id"
              :label="`${s.lessonDate} ${s.startTime}-${s.endTime} ${s.topic || ''}`"
              :value="s.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :disabled="!hasSchedule" v-hasPermi="['saas:edu-attendance:create']" @click="generate">生成名单</el-button>
        </el-form-item>
      </el-form>

      <div v-if="hasSchedule && rows.length" class="summary">
        共 {{ rows.length }} 人：未到 {{ summary[0] }} / 到场 {{ summary[1] }} / 迟到
        {{ summary[2] }} / 请假 {{ summary[3] }}
      </div>

      <el-table v-loading="loading" :data="rows" border stripe size="small">
        <el-table-column type="index" label="#" width="50" align="center" />
        <el-table-column prop="studentName" label="学员" min-width="120">
          <template #default="{ row }">{{ row.studentName || `#${row.studentId}` }}</template>
        </el-table-column>
        <el-table-column prop="studentPhone" label="手机号" width="130">
          <template #default="{ row }">{{ row.studentPhone || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="140" align="center">
          <template #default="{ row }">
            <el-select v-model="row.status" size="small" style="width: 100px">
              <el-option
                v-for="s in statusOptions"
                :key="s.value"
                :label="s.label"
                :value="s.value"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="签到时间" width="180" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
            <span class="check-time">{{ formatDate(row.checkTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="160">
          <template #default="{ row }">
            <el-input v-model="row.remark" size="small" placeholder="可选" />
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <el-empty
        v-if="!rows.length && !loading"
        :description="hasSchedule ? '还没有名单，点「生成名单」按报名通过的学员生成' : '先选班级与课次'"
      />
    </el-card>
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
.summary {
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.check-time {
  margin-left: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
