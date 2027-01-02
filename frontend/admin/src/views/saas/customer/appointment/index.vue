<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="appointment-page">
    <ContentWrap>
      <div class="toolbar-row">
        <div class="toolbar-left">
          <el-radio-group v-model="viewMode" @change="handleViewChange">
            <el-radio-button value="calendar">
              <Icon icon="ep:calendar" class="mr-5px" /> 日历
            </el-radio-button>
            <el-radio-button value="list">
              <Icon icon="ep:list" class="mr-5px" /> 列表
            </el-radio-button>
          </el-radio-group>

          <el-tree-select
            v-model="filter.storeId"
            :data="deptList"
            :props="{ label: 'name', value: 'id', children: 'children' }"
            check-strictly
            default-expand-all
            clearable
            placeholder="全部门店"
            class="!w-180px"
            @change="handleQuery"
          />
          <el-select
            v-model="filter.status"
            placeholder="全部状态"
            clearable
            class="!w-140px"
            @change="handleQuery"
          >
            <el-option
              v-for="(v, k) in APPOINTMENT_STATUS"
              :key="k"
              :label="v.label"
              :value="Number(k)"
            />
          </el-select>
          <el-input
            v-model="filter.keyword"
            placeholder="客户姓名 / 手机号"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          >
            <template #append>
              <el-button @click="handleQuery"><Icon icon="ep:search" /></el-button>
            </template>
          </el-input>
        </div>

        <div class="toolbar-right">
          <el-button @click="refreshAll">
            <Icon icon="ep:refresh" class="mr-5px" /> 刷新
          </el-button>
          <el-button
            type="primary"
            @click="formRef?.open()"
            v-hasPermi="['saas:customer:appointment:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增预约
          </el-button>
        </div>
      </div>

      <!-- ============ 日历视图 ============ -->
      <el-row v-if="viewMode === 'calendar'" :gutter="16">
        <el-col :xs="24" :md="15">
          <AppointmentCalendar
            :model-value="selectedDate"
            :counts="monthCounts"
            @update:model-value="handleDateChange"
          />
        </el-col>
        <el-col :xs="24" :md="9">
          <AppointmentDayPanel
            :title="selectedDay"
            :list="dayList"
            :loading="dayLoading"
            @refresh="refreshAll"
            @edit="(row) => formRef?.open(row)"
            @delete="handleDelete"
          />
        </el-col>
      </el-row>

      <!-- ============ 列表视图 ============ -->
      <template v-else>
        <el-table v-loading="listLoading" :data="list" class="saas-table" row-key="id">
          <el-table-column label="预约时间" width="160" class-name="tabular-nums">
            <template #default="{ row }">
              {{ row.appointTime ? formatDate(row.appointTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </template>
          </el-table-column>
          <el-table-column label="客户" min-width="150">
            <template #default="{ row }">
              <div class="cell-main">{{ row.customerName }}</div>
              <div class="cell-sub">{{ row.phone || '无电话' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="APPOINTMENT_STATUS[row.status]?.type || 'info'" effect="light" round>
                {{ APPOINTMENT_STATUS[row.status]?.label || '未知' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="备注" prop="remark" min-width="180" show-overflow-tooltip />
          <el-table-column label="创建时间" width="160" align="center">
            <template #default="{ row }">
              <span v-if="row.createTime" class="tabular-nums">
                {{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}
              </span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="状态操作" width="180" align="center">
            <template #default="{ row }">
              <AppointmentStatusActions :row="row" @success="getList" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" align="center" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="formRef?.open(row)"
                v-hasPermi="['saas:customer:appointment:update']"
              >
                编辑
              </el-button>
              <el-button
                link
                type="danger"
                @click="handleDelete(row)"
                v-hasPermi="['saas:customer:appointment:delete']"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
<TableEmptyState>
            <el-empty description="没有符合条件的预约" />
          </TableEmptyState>
</template>
        </el-table>

        <Pagination
          :total="total"
          v-model:page="queryParams.pageNo"
          v-model:limit="queryParams.pageSize"
          @pagination="getList"
        />
      </template>
    </ContentWrap>

    <AppointmentForm ref="formRef" @success="refreshAll" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getSimpleDeptList } from '@/api/system/dept'
import {
  APPOINTMENT_STATUS,
  getAppointmentPage,
  deleteAppointment
} from '@/api/saas/customer'
import AppointmentCalendar from './AppointmentCalendar.vue'
import AppointmentForm from './AppointmentForm.vue'
import AppointmentDayPanel from './AppointmentDayPanel.vue'
import AppointmentStatusActions from './AppointmentStatusActions.vue'

defineOptions({ name: 'SaasCustomerAppointment' })

useTitle('门店预约')

const message = useMessage()

const viewMode = ref<'calendar' | 'list'>('calendar')
const deptList = ref<any[]>([])

/** 筛选条件（日历与列表共用，切视图不用重填） */
const filter = reactive({
  storeId: undefined as number | undefined,
  status: undefined as number | undefined,
  keyword: undefined as string | undefined
})

// 日历
const selectedDate = ref(new Date())
const monthCounts = ref<Record<string, number>>({})
const dayList = ref<any[]>([])
const dayLoading = ref(false)
/** 已经拉过角标的月份（'YYYY-MM'），避免每次点日期都重拉整月 */
const loadedMonth = ref('')

// 列表
const listLoading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const queryParams = reactive({ pageNo: 1, pageSize: 20 })

const formRef = ref<InstanceType<typeof AppointmentForm>>()

const toDayString = (date: Date) => formatDate(date, 'YYYY-MM-DD')
const monthOf = (date: Date) => toDayString(date).slice(0, 7)

const selectedDay = computed(() => toDayString(selectedDate.value))
const timeOf = (time?: string) => (time ? formatDate(time, 'HH:mm') : '—')

/** 整月角标：按区间一次拉回来，避免 30 个格子各打一次接口 */
const loadMonth = async () => {
  const date = selectedDate.value
  const year = date.getFullYear()
  const month = date.getMonth()
  const begin = new Date(year, month, 1)
  // new Date(y, m+1, 0) = 当月最后一天
  const end = new Date(year, month + 1, 0)
  const data = await getAppointmentPage({
    pageNo: 1,
    pageSize: 200,
    appointDateBegin: toDayString(begin),
    appointDateEnd: toDayString(end),
    storeId: filter.storeId,
    status: filter.status
  }).catch(() => null)
  const counts: Record<string, number> = {}
  for (const item of data?.list || []) {
    const day = item.appointTime ? String(item.appointTime).slice(0, 10) : ''
    if (day) counts[day] = (counts[day] || 0) + 1
  }
  monthCounts.value = counts
  loadedMonth.value = monthOf(date)
}

const loadDay = async () => {
  dayLoading.value = true
  try {
    const data = await getAppointmentPage({
      pageNo: 1,
      pageSize: 100,
      appointDate: selectedDay.value,
      storeId: filter.storeId,
      status: filter.status
    })
    dayList.value = data.list || []
  } finally {
    dayLoading.value = false
  }
}

const getList = async () => {
  listLoading.value = true
  try {
    const data = await getAppointmentPage({
      ...queryParams,
      ...filter
    })
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    listLoading.value = false
  }
}

/** 点日历上的某天：月份没变就只重拉当天，变了连整月角标一起重拉 */
const handleDateChange = (date: Date) => {
  selectedDate.value = date
  if (monthOf(date) !== loadedMonth.value) {
    loadMonth()
  }
  loadDay()
}

const handleViewChange = () => {
  if (viewMode.value === 'calendar') {
    loadMonth()
    loadDay()
  } else {
    getList()
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  if (viewMode.value === 'calendar') {
    loadMonth()
    loadDay()
  } else {
    getList()
  }
}

const refreshAll = () => {
  handleQuery()
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除「${row.customerName}」在 ${timeOf(row.appointTime)} 的预约吗？删除后不可恢复。`)
  await deleteAppointment(row.id)
  message.success('已删除')
  refreshAll()
}

onMounted(async () => {
  deptList.value = (await getSimpleDeptList().catch(() => [])) || []
  loadMonth()
  loadDay()
})
</script>

<style lang="scss" scoped>
.appointment-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.toolbar-left,
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

/* ============ 通用 ============ */
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
