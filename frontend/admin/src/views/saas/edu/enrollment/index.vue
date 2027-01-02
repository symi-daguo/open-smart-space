<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as EnrollmentApi from '@/api/saas/edu/enrollment'
import * as StudentApi from '@/api/saas/edu/student'
import * as ClassApi from '@/api/saas/edu/clazz'

defineOptions({ name: 'EduEnrollment' })

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const students = ref<any[]>([])
const classes = ref<any[]>([])
const query = reactive({
  pageNo: 1,
  pageSize: 10,
  studentId: undefined as number | undefined,
  classId: undefined as number | undefined,
  status: undefined as number | undefined
})

const dialogVisible = ref(false)
const form = reactive<any>({
  id: undefined,
  studentId: undefined,
  classId: undefined,
  fee: 0,
  paidAmount: 0,
  payStatus: 0,
  remark: ''
})

const statusText = (v: number) => ({ 0: '待审', 1: '已通过', 2: '已驳回', 3: '已取消' }[v] || '-')
const statusType = (v: number) => ({ 0: 'warning', 1: 'success', 2: 'info', 3: 'danger' }[v] || 'info')
const payText = (v: number) => ({ 0: '未付', 1: '部分', 2: '已付', 3: '已退' }[v] || '-')

async function loadOptions() {
  const [s, c]: any[] = await Promise.all([StudentApi.getStudentList(), ClassApi.getClassList()])
  students.value = s || []
  classes.value = c || []
}

async function load() {
  loading.value = true
  try {
    const data: any = await EnrollmentApi.getEnrollmentPage(query)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.studentId = undefined
  query.classId = undefined
  query.status = undefined
  query.pageNo = 1
  load()
}

function openCreate() {
  Object.assign(form, {
    id: undefined,
    studentId: undefined,
    classId: undefined,
    fee: 0,
    paidAmount: 0,
    payStatus: 0,
    remark: ''
  })
  dialogVisible.value = true
}

/** 选班级时自动带出该班学费，避免手填漏填 */
function onClassChange(id: number) {
  const c = classes.value.find((x) => x.id === id)
  if (c && c.fee != null) form.fee = c.fee
}

async function submit() {
  if (!form.studentId || !form.classId) {
    ElMessage.warning('学员与班级必填')
    return
  }
  await EnrollmentApi.createEnrollment({ ...form })
  ElMessage.success('已提交报名（待审核）')
  dialogVisible.value = false
  load()
}

async function approve(row: any) {
  await EnrollmentApi.approveEnrollment(row.id)
  ElMessage.success('审核通过，已占用名额')
  load()
}

async function reject(row: any) {
  await EnrollmentApi.rejectEnrollment(row.id)
  ElMessage.success('已驳回')
  load()
}

async function cancel(row: any) {
  await ElMessageBox.confirm(`取消「${row.studentName}」的报名？已占名额会释放。`, '提示', {
    type: 'warning'
  })
  await EnrollmentApi.cancelEnrollment(row.id)
  ElMessage.success('已取消')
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
          <span class="title">报名管理</span>
          <el-button type="primary" v-hasPermi="['saas:edu-enrollment:create']" @click="openCreate">新增报名</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search">
        <el-form-item label="学员">
          <el-select v-model="query.studentId" placeholder="全部" clearable filterable style="width: 160px">
            <el-option v-for="s in students" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级">
          <el-select v-model="query.classId" placeholder="全部" clearable filterable style="width: 200px">
            <el-option v-for="c in classes" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="待审" :value="0" />
            <el-option label="已通过" :value="1" />
            <el-option label="已驳回" :value="2" />
            <el-option label="已取消" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" border stripe size="small">
        <el-table-column prop="studentName" label="学员" width="110" />
        <el-table-column prop="studentPhone" label="手机号" width="130" />
        <el-table-column prop="className" label="班级" min-width="180" show-overflow-tooltip />
        <el-table-column prop="fee" label="应缴" width="100" align="right" />
        <el-table-column prop="paidAmount" label="已缴" width="100" align="right" />
        <el-table-column label="缴费" width="90" align="center">
          <template #default="{ row }">{{ payText(row.payStatus) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right" align="center">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 0"
              link
              type="success"
              size="small"
              v-hasPermi="['saas:edu-enrollment:update']"
              @click="approve(row)"
            >
              通过
            </el-button>
            <el-button v-if="row.status === 0" link type="warning" size="small" v-hasPermi="['saas:edu-enrollment:update']" @click="reject(row)">
              驳回
            </el-button>
            <el-button
              v-if="row.status !== 3"
              link
              type="danger"
              size="small"
              v-hasPermi="['saas:edu-enrollment:update']"
              @click="cancel(row)"
            >
              取消
            </el-button>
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

    <el-dialog v-model="dialogVisible" title="新增报名" width="520px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="学员" required>
          <el-select v-model="form.studentId" filterable style="width: 100%">
            <el-option v-for="s in students" :key="s.id" :label="`${s.name} ${s.phone || ''}`" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级" required>
          <el-select v-model="form.classId" filterable style="width: 100%" @change="onClassChange">
            <el-option
              v-for="c in classes"
              :key="c.id"
              :label="`${c.name}（${c.enrolled || 0}/${c.capacity > 0 ? c.capacity : '不限'}）`"
              :value="c.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="应缴费用">
          <el-input-number v-model="form.fee" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="已缴金额">
          <el-input-number v-model="form.paidAmount" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submit">提交</el-button>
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
