<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="aftersale-page">
    <!-- 5 张状态卡：门店每天开工先看「有多少没人管」，卡片本身就是筛选器 -->
    <div class="stat-row">
      <div
        v-for="s in statCards"
        :key="s.status ?? 'all'"
        class="stat-card"
        :class="{ 'is-active': queryParams.status === s.status }"
        @click="handleStatClick(s.status)"
      >
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.count }} <span class="unit">单</span></div>
        <div class="stat-sub">{{ s.hint }}</div>
        <div class="stat-bar" :style="{ background: s.color }"></div>
      </div>
    </div>

    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="搜索">
          <el-input
            v-model="queryParams.keyword"
            placeholder="工单号 / 联系人 / 电话"
            clearable
            class="!w-240px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in AFTERSALE_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="queryParams.typeId" placeholder="全部" clearable class="!w-150px">
            <el-option v-for="t in typeOptions" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="处理人">
          <el-select v-model="queryParams.assignUserId" placeholder="全部" clearable filterable class="!w-160px">
            <el-option v-for="u in userOptions" :key="u.id" :label="u.nickname" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="创建时间">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            class="!w-260px"
            @change="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm()" v-hasPermi="['saas:aftersale:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建工单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="list-head">
        <span>共 {{ total }} 单</span>
        <span class="today">今日新增 <b>{{ stat.todayNew }}</b> 单</span>
      </div>
      <el-table v-loading="loading" :data="list" row-key="id" @row-click="(row: any) => openDetail(row.id)">
        <el-table-column label="工单号" prop="ticketNo" width="150" class-name="tabular-nums" />
        <!-- 不能加 show-overflow-tooltip：它按纯文本单行截断，会把后面的
             「已删除」标签一起吃掉（截图上看着就是标签不存在）。改成 flex + 名字省略。 -->
        <el-table-column label="客户" min-width="190">
          <template #default="{ row }">
            <span class="cust-cell">
              <span class="cust-name">{{ row.customerName || '—' }}</span>
              <!-- 客户被删了但工单要留着：名字照显示，标一下「已删除」，
                   免得客服以为客户信息丢了去翻资料 -->
              <el-tag v-if="row.customerDeleted" size="small" type="info">已删除</el-tag>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110" align="center">
          <template #default="{ row }">{{ row.typeName || '—' }}</template>
        </el-table-column>
        <el-table-column label="问题描述" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="problem">{{ row.problemDesc || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="AFTERSALE_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ AFTERSALE_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="紧急" width="70" align="center">
          <template #default="{ row }">
            <span v-if="row.urgency === 2" class="urgent">紧急</span>
            <span v-else class="text-muted">普通</span>
          </template>
        </el-table-column>
        <el-table-column label="设备" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.isSecondVisit" class="urgent">二次上门</span>
            <span v-if="row.deviceModel || row.sn" class="text-muted">
              {{ [row.deviceModel, row.sn].filter(Boolean).join(' · ') }}
            </span>
            <span v-else-if="!row.isSecondVisit" class="text-muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="处理人" width="110" align="center">
          <template #default="{ row }">{{ row.assignUserName || '—' }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="150" class-name="tabular-nums">
          <template #default="{ row }">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openDetail(row.id)">详情</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click.stop="openForm(row.id)"
              v-hasPermi="['saas:aftersale:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click.stop="handleDelete(row)"
              v-hasPermi="['saas:aftersale:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <AftersaleForm ref="formRef" @success="refresh" />
    <AftersaleDetail ref="detailRef" @refresh="refresh" @edit="openForm" />
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getSimpleUserList } from '@/api/system/user'
import { AFTERSALE_STATUS, getAftersalePage, deleteAftersale, getAftersaleStat, getTypeList } from '@/api/saas/aftersale'
import AftersaleForm from './AftersaleForm.vue'
import AftersaleDetail from './AftersaleDetail.vue'

defineOptions({ name: 'SaasAftersale' })

useTitle('售后工单')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const formRef = ref()
const detailRef = ref()
const typeOptions = ref<any[]>([])
const userOptions = ref<any[]>([])
const dateRange = ref<any>()
const stat = ref<any>({ pending: 0, accepted: 0, inService: 0, finished: 0, total: 0, todayNew: 0 })

const route = useRoute()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: undefined as string | undefined,
  status: undefined as number | undefined,
  typeId: undefined as number | undefined,
  assignUserId: undefined as number | undefined
})

/** 4 张状态卡 + 1 张全部：已取消不进状态卡（取消的单不需要天天盯着），列表里仍可筛 */
const statCards = computed(() => {
  const colorOf: Record<number, string> = {
    1: PALETTE['ef4444'],
    2: PALETTE['f59e0b'],
    3: PALETTE['2157ac'],
    4: PALETTE['10b981']
  }
  const countOf: Record<number, number> = {
    1: stat.value.pending,
    2: stat.value.accepted,
    3: stat.value.inService,
    4: stat.value.finished
  }
  const hintOf: Record<number, string> = {
    1: '没人接的要盯',
    2: '等师傅点接单',
    3: '师傅在干活',
    4: '待关单归档'
  }
  const cards = [1, 2, 3, 4].map((status) => ({
    status: status as number | undefined,
    label: AFTERSALE_STATUS[status]?.label || '未知',
    count: Number(countOf[status] || 0),
    hint: hintOf[status],
    color: colorOf[status]
  }))
  cards.push({
    status: undefined,
    label: '全部工单',
    count: Number(stat.value.total || 0),
    hint: `今日新增 ${Number(stat.value.todayNew || 0)} 单`,
    color: PALETTE['64748b']
  })
  return cards
})

const buildParams = () => {
  const params: any = { ...queryParams }
  if (dateRange.value && dateRange.value.length === 2) {
    params.createTimeBegin = `${dateRange.value[0]} 00:00:00`
    params.createTimeEnd = `${dateRange.value[1]} 23:59:59`
  }
  return params
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getAftersalePage(buildParams())
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const getStat = async () => {
  // 没有 stat 权限时卡片显示 0，不影响列表（列表只要 query 权限）
  stat.value = (await getAftersaleStat().catch(() => stat.value)) || stat.value
}

const refresh = async () => {
  await Promise.all([getList(), getStat()])
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.keyword = undefined
  queryParams.status = undefined
  queryParams.typeId = undefined
  queryParams.assignUserId = undefined
  dateRange.value = undefined
  handleQuery()
}

const handleStatClick = (status?: number) => {
  if (status === undefined) {
    queryParams.status = undefined
  } else {
    queryParams.status = queryParams.status === status ? undefined : status
  }
  handleQuery()
}

const openForm = (id?: number) => {
  formRef.value.open(id)
}

const openDetail = (id: number) => {
  detailRef.value.open(id)
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除工单「${row.ticketNo}」吗？删除后流转记录仍保留，但列表不再显示。`)
  await deleteAftersale(row.id)
  message.success('删除成功')
  await refresh()
}

onMounted(async () => {
  // 工作台待办「待处理工单」直达：?status=1 落地即筛选
  if (route.query.status != null && route.query.status !== '') {
    queryParams.status = Number(route.query.status)
  }
  await refresh()
  // 下拉数据失败不该让整页白屏：类型/人员拉不到时只是筛选项为空
  typeOptions.value = (await getTypeList().catch(() => [])) || []
  userOptions.value = (await getSimpleUserList().catch(() => [])) || []
})
</script>

<style lang="scss" scoped>
.cust-cell {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: 100%;
}

.cust-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.aftersale-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;

  @media (max-width: 1100px) {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  @media (max-width: 700px) {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.stat-card {
  position: relative;
  padding: 16px 16px 16px;
  background: var(--surface-card);
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
  overflow: hidden;

  &:hover {
    border-color: var(--el-color-primary-light-7);
    box-shadow: 0 2px 10px rgba(33, 87, 172, 0.08);
  }

  &.is-active {
    border-color: var(--color-palette-2157ac);
  }

  .stat-label {
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  .stat-value {
    margin-top: 4px;
    font-size: 22px;
    font-weight: 700;
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;

    .unit {
      font-size: 12px;
      font-weight: 400;
      color: var(--text-secondary, var(--color-palette-8a8a9e));
      margin-left: 4px;
    }
  }

  .stat-sub {
    margin-top: 4px;
    font-size: 11px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  .stat-bar {
    position: absolute;
    left: 0;
    bottom: 0;
    width: 100%;
    height: 3px;
  }
}

.list-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 4px 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  .today b {
    color: var(--accent-text);
    font-variant-numeric: tabular-nums;
  }
}

.problem {
  color: var(--text-primary, var(--color-palette-17407f));
}

.urgent {
  color: var(--danger-text);
  font-weight: 600;
  font-size: 12px;
}

.text-muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-size: 12px;
}

:deep(.el-table__row) {
  cursor: pointer;
}
</style>
