<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="project-page">
    <ContentWrap>
      <!-- 搜索工作栏 -->
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
        <el-form-item label="项目名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="小区 / 楼盘"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目编号" prop="projectNo">
          <el-input
            v-model="queryParams.projectNo"
            placeholder="XMyyyyMMdd..."
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目经理" prop="managerId">
          <el-select
            v-model="queryParams.managerId"
            placeholder="全部"
            clearable
            filterable
            class="!w-160px"
          >
            <el-option v-for="u in userList" :key="u.id" :label="u.nickname" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option
              v-for="(v, k) in PROJECT_STATUS"
              :key="k"
              :label="v.label"
              :value="Number(k)"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:project:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新增项目
          </el-button>
          <el-button plain @click="openMyTasks">
            <Icon icon="ep:list" class="mr-5px" /> 我的待办
          </el-button>
          <el-button
            type="danger"
            plain
            :disabled="selectedIds.length === 0"
            @click="handleDeleteBatch"
            v-hasPermi="['saas:project:delete']"
          >
            <Icon icon="ep:delete" class="mr-5px" /> 批量删除
          </el-button>
          <el-radio-group v-model="viewMode" class="view-switch" @change="persistViewMode">
            <el-radio-button value="card">卡片</el-radio-button>
            <el-radio-button value="table">表格</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap v-if="viewMode === 'table'">
      <div class="table-scroll">
      <el-table
        v-loading="loading"
        :data="list"
        class="saas-table"
        row-key="id"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column label="项目" min-width="220">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div class="cell-sub">
              {{ row.projectNo || '-' }}
              <span v-if="row.customerName"> · {{ row.customerName }}</span>
              <span v-if="row.contractNo"> · {{ row.contractNo }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="项目经理" width="110">
          <template #default="{ row }">{{ userName(row.managerId) }}</template>
        </el-table-column>
        <!-- 196px 装不下「yyyy-MM-dd ~ yyyy-MM-dd」这个长度，实测会折成两行（11- 和 27 分开）。
         按等宽字体 23 字符 + 左右 padding 估算，220 够用。 -->
        <el-table-column label="计划工期" width="220" class-name="tabular-nums">
          <template #default="{ row }">
            <span v-if="row.startDate || row.planEndDate">
              {{ row.startDate || '—' }} ~ {{ row.planEndDate || '—' }}
            </span>
            <span v-else class="cell-sub">未排期</span>
          </template>
        </el-table-column>
        <el-table-column label="施工进度" min-width="170">
          <template #default="{ row }">
            <el-progress
              :percentage="row.progress || 0"
              :stroke-width="8"
              :color="progressColor(row.progress)"
            />
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="PROJECT_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ PROJECT_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="400" align="center" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <el-button link type="primary" @click="openMatrix(row.id)">施工看板</el-button>
              <el-button
                v-if="row.status === 1"
                link
                type="warning"
                v-hasPermi="['saas:project:update']"
                @click="handleStatusChange(row, 2)"
              >
                施工中
              </el-button>
              <el-button
                v-if="row.status === 2"
                link
                type="success"
                v-hasPermi="['saas:project:update']"
                @click="handleStatusChange(row, 3)"
              >
                已完成
              </el-button>
              <el-button
                v-if="row.status === 1 || row.status === 2"
                link
                type="danger"
                v-hasPermi="['saas:project:update']"
                @click="handleStatusChange(row, 4)"
              >
                作废
              </el-button>
              <el-dropdown trigger="click" @command="(cmd: string) => goDocs(cmd, row.id)">
                <el-button link type="primary">
                  单据<Icon icon="ep:arrow-down" class="ml-2px" />
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="acceptance">验收单</el-dropdown-item>
                    <el-dropdown-item command="dispatch">派工单</el-dropdown-item>
                    <el-dropdown-item command="inspection">巡检单</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
              <!-- 签约：未签约才给按钮；签约中给 tag + 取消；已签约只读 -->
              <el-button v-if="signStatusOf(row) === 1" link type="primary" v-hasPermi="['saas:project:sign']" @click="openSign(row)">签约</el-button>
              <template v-else-if="signStatusOf(row) === 2">
                <el-tag :type="PROJECT_SIGN_STATUS[2].type" effect="light" size="small">签约中</el-tag>
                <el-button link type="danger" v-hasPermi="['saas:project:sign-cancel']" @click="handleCancelSign(row)">取消</el-button>
              </template>
              <el-tag v-else :type="PROJECT_SIGN_STATUS[3].type" effect="light" size="small">已签约</el-tag>
              <el-button
                link
                type="primary"
                @click="openForm('update', row.id)"
                v-hasPermi="['saas:project:update']"
              >
                编辑
              </el-button>
              <el-button
                link
                type="danger"
                @click="handleDelete(row.id, row.name)"
                v-hasPermi="['saas:project:delete']"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      </div>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <ContentWrap v-else>
      <div v-loading="loading" class="card-grid">
        <el-empty v-if="!loading && list.length === 0" description="暂无项目" />
        <ProjectCard
          v-for="row in list"
          :key="row.id"
          :project="row"
          :user-map="userMap"
          @overview="openOverview"
          @matrix="openMatrix"
          @edit="(row) => openForm('update', row.id)"
          @sign="openSign"
          @docs="goDocs"
          @status="handleStatusChange"
          @delete="(row) => handleDelete(row.id, row.name)"
        />
      </div>
      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- 新增 / 修改 -->
    <ProjectForm ref="formRef" @success="getList" />
    <!-- 8 × 5 施工矩阵 -->
    <Matrix ref="matrixRef" @change="getList" />
    <!-- 项目签约：选模板 → 填内容 → 建合同草稿 -->
    <SignContractDialog ref="signRef" @success="getList" />
    <!-- 项目总览抽屉 -->
    <ProjectOverviewDrawer ref="overviewRef" :user-map="userMap" @open-matrix="openMatrix" @edit="(row) => openForm('update', row.id)" @sign="openSign" @refresh="getList" />

    <!-- 我的待办：跨项目看「我手上还有什么活」 -->
    <el-drawer v-model="myTaskVisible" title="我的待办" size="min(520px, calc(100vw - 16px))">
      <div v-loading="myTaskLoading">
        <el-empty v-if="!myTaskLoading && myTasks.length === 0" description="手上没有未完工的任务" />
        <div v-for="task in myTasks" :key="task.id" class="task-item">
          <div class="task-main">
            <span class="task-project">{{ task.projectName || '未知项目' }}</span>
            <el-tag size="small" :type="taskStatusCfg(task.status)?.type || 'info'" effect="light">
              {{ taskStatusCfg(task.status)?.label }}
            </el-tag>
          </div>
          <div class="task-sub">{{ task.stageName }} · {{ task.action }}</div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useTitle } from '@/hooks/web/useTitle'
import {
  PROJECT_STATUS,
  TASK_STATUS,
  getProjectPage,
  deleteProject,
  deleteProjectList,
  updateProjectStatus,
  getMyTasks,
  type ProjectTaskVO
} from '@/api/saas/project'
import { getSimpleUserList } from '@/api/system/user'
import { PROJECT_SIGN_STATUS, cancelProjectSign } from '@/api/saas/project/sign'
import ProjectForm from './ProjectForm.vue'
import Matrix from './Matrix.vue'
import SignContractDialog from './SignContractDialog.vue'
import ProjectCard from './ProjectCard.vue'
import ProjectOverviewDrawer from './ProjectOverviewDrawer.vue'

defineOptions({ name: 'SaasProject' })

useTitle('项目施工')

const message = useMessage()
const router = useRouter()
const route = useRoute()

/**
 * 跳到该项目的单据页
 *
 * 用 query 带 projectId 而不是新开一个「项目单据」抽屉：
 * 三张单据本身是独立菜单页（有自己的分页、筛选、权限点），
 * 在项目行里再实现一套卡片列表，等于两套入口两种行为。
 */
const goDocs = (type: string, projectId: number | string) => {
  router.push({ path: `/project/${type}`, query: { projectId: String(projectId) } })
}

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const selectedIds = ref<number[]>([])
const queryFormRef = ref()
const formRef = ref()
const matrixRef = ref()
const signRef = ref()
const overviewRef = ref()
const userList = ref<any[]>([])

/** 卡片 / 表格视图偏好，localStorage 记忆；默认卡片 */
const VIEW_MODE_KEY = 'saas-project-view'
const viewMode = ref<'card' | 'table'>(localStorage.getItem(VIEW_MODE_KEY) === 'table' ? 'table' : 'card')
const persistViewMode = () => localStorage.setItem(VIEW_MODE_KEY, viewMode.value)

/** 用户 id → 姓名映射，卡片 / 看板 / 时间轴共用 */
const userMap = computed<Record<number, string>>(() =>
  Object.fromEntries(userList.value.map((u) => [Number(u.id), u.nickname]))
)

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  projectNo: undefined as string | undefined,
  managerId: undefined as number | undefined,
  status: undefined as number | undefined,
  signStatus: undefined as number | undefined
})

const userName = (id?: number) => {
  if (!id) return '-'
  return userList.value.find((u) => u.id === id)?.nickname || `#${id}`
}

/** 模板里不能直接 TASK_STATUS[number]，TS 会报没有数字索引签名 */
const taskStatusCfg = (status?: number) => TASK_STATUS[(status ?? 0) as keyof typeof TASK_STATUS]

const progressColor = (progress?: number) => {
  const p = progress || 0
  if (p >= 100) return PALETTE['10b981']
  if (p >= 60) return PALETTE['2157ac']
  if (p > 0) return PALETTE['f59e0b']
  return PALETTE['c9cad6']
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getProjectPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.name = undefined
  queryParams.projectNo = undefined
  queryParams.managerId = undefined
  queryParams.status = undefined
  handleQuery()
}

const handleSelectionChange = (rows: any[]) => {
  selectedIds.value = rows.map((r) => r.id)
}

/**
 * 项目状态流转：唯一入口是 PUT /saas/project/status。
 * 1 待开工 → 2 施工中 → 3 已完成；1/2 → 4 已作废。创建/更新接口不再接受 status，
 * 所以这里不碰编辑表单，只调状态接口后刷新列表。
 */
const STATUS_ACTION_LABEL: Record<number, string> = { 2: '施工中', 3: '已完成', 4: '作废' }
const handleStatusChange = async (row: any, status: number) => {
  try {
    await message.confirm(
      `确认将「${row.name}」流转为「${STATUS_ACTION_LABEL[status]}」？`,
      '项目状态流转'
    )
  } catch {
    return
  }
  await updateProjectStatus(row.id, status)
  message.success('状态已更新')
  await getList()
}

const openForm = (type: string, id?: number | string) => {
  formRef.value.open(type, id)
}

const openMatrix = (id: number | string) => {
  matrixRef.value.open(id)
}

const openOverview = (
  id: number | string,
  tab: 'summary' | 'board' | 'timeline' = 'summary'
) => {
  overviewRef.value?.open(id, tab)
}

/**
 * 路由 query 直达：
 *  - ?overview=<id> 打开项目总览抽屉（不依赖列表已加载）
 *  - ?matrix=<id>   打开施工矩阵
 *  - ?id=<id>       打开编辑表单（保持原行为）
 * 雪花 id 一律原样传字符串，禁止 Number() 转换。
 */
const applyRouteQuery = () => {
  const overview = route.query.overview
  const matrix = route.query.matrix
  const directId = route.query.id
  if (overview) {
    openOverview(String(overview), route.query.tab === 'timeline' ? 'timeline' : 'summary')
  } else if (matrix) {
    openMatrix(String(matrix))
  } else if (directId) {
    openForm('update', String(directId))
  }
}

watch(() => route.query, applyRouteQuery)

// ============ 签约 ============
/** 历史行可能没有 signStatus（加列前建的），一律按「未签约」展示 */
const signStatusOf = (row: any) => Number(row.signStatus ?? 1)

const openSign = (row: any) => signRef.value.open(row)

/** 取消签约：只解绑合同，不代作废 —— 草稿仍在电子合同页，由人决定去留 */
const handleCancelSign = async (row: any) => {
  await message.delConfirm(`确定取消「${row.name}」的签约吗？合同会与项目解绑，但不会自动作废。`)
  await cancelProjectSign(row.id)
  message.success('已取消签约')
  await getList()
}

const handleDelete = async (id: number, name: string) => {
  await message.delConfirm(`确定删除项目「${name}」吗？该项目的施工任务会一并删除。`)
  await deleteProject(id)
  message.success('删除成功')
  await getList()
}

const handleDeleteBatch = async () => {
  await message.delConfirm(`确定删除选中的 ${selectedIds.value.length} 个项目吗？施工任务会一并删除。`)
  await deleteProjectList(selectedIds.value)
  message.success('删除成功')
  await getList()
}

// ============ 我的待办 ============
const myTaskVisible = ref(false)
const myTaskLoading = ref(false)
const myTasks = ref<ProjectTaskVO[]>([])

const openMyTasks = async () => {
  myTaskVisible.value = true
  myTaskLoading.value = true
  try {
    myTasks.value = (await getMyTasks()) || []
  } finally {
    myTaskLoading.value = false
  }
}

onMounted(async () => {
  // 项目经理 / 看板负责人姓名，用户列表拉一次即可
  userList.value = (await getSimpleUserList()) || []
  // 工作台待办「待签约项目」直达：?signStatus=1 落地即筛选
  const signStatus = route.query.signStatus
  if (signStatus != null && signStatus !== '') {
    queryParams.signStatus = Number(signStatus)
  }
  await getList()
  applyRouteQuery()
})
</script>

<style lang="scss" scoped>
.project-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* 操作列按钮多：用 flex 自动换行 + 统一间距，避免列宽不足时按钮贴在一起 */
.op-cell {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 4px 8px;
}

.op-cell :deep(.el-button),
.op-cell :deep(.el-dropdown) {
  margin-left: 0;
}

.op-cell :deep(.el-button + .el-button) {
  margin-left: 0;
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.task-item {
  padding: 12px 4px;
  border-bottom: 1px solid var(--border-base, var(--color-palette-f0f1f6));

  &:last-child {
    border-bottom: none;
  }
}

.task-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.task-project {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.task-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.view-switch {
  margin-left: 8px;
}

/* 卡片网格：宽屏多列，平板两列，手机单列，不横向溢出 */
.card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.table-scroll {
  overflow-x: auto;
}

.view-switch :deep(.el-radio-button__inner) {
  min-height: 40px;
}

@media (max-width: 640px) {
  .card-grid {
    grid-template-columns: 1fr;
  }

  /* 筛选栏允许换行，输入框占满整行，避免 390 宽度下挤压溢出 */
  :deep(.el-form--inline .el-form-item) {
    margin-right: 12px;
  }

  :deep(.el-input),
  :deep(.el-select) {
    width: 100% !important;
  }
}

@media (min-width: 641px) and (max-width: 900px) {
  .card-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
