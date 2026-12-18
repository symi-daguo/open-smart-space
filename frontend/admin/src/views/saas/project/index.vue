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
            placeholder="XM2026..."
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
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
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
        <!-- 196px 装不下「2026-10-28 ~ 2026-11-27」这个长度，实测会折成两行（11- 和 27 分开）。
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
          </template>
        </el-table-column>
      </el-table>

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

    <!-- 我的待办：跨项目看「我手上还有什么活」 -->
    <el-drawer v-model="myTaskVisible" title="我的待办" size="520px">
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
import { ref, reactive, onMounted } from 'vue'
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
const goDocs = (type: string, projectId: number) => {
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
const userList = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  projectNo: undefined as string | undefined,
  managerId: undefined as number | undefined,
  status: undefined as number | undefined
})

const userName = (id?: number) => {
  if (!id) return '-'
  return userList.value.find((u) => u.id === id)?.nickname || `#${id}`
}

/** 模板里不能直接 TASK_STATUS[number]，TS 会报没有数字索引签名 */
const taskStatusCfg = (status?: number) => TASK_STATUS[(status ?? 0) as keyof typeof TASK_STATUS]

const progressColor = (progress?: number) => {
  const p = progress || 0
  if (p >= 100) return '#10b981'
  if (p >= 60) return '#2157ac'
  if (p > 0) return '#f59e0b'
  return '#c9cad6'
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

const openMatrix = (id: number) => {
  matrixRef.value.open(id)
}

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
  await getList()
  /*
   * 支持外部直达某条记录：`/project/list?id=xxx`
   *
   * 来源是工作台日历的事件（点「项目开工」直接打开那个项目），
   * 也可能是聊天里发的链接。列表先加载再开弹窗 —— 反过来的话弹窗里
   * 查详情时列表还没就绪，会出现空表单。
   */
  const directId = route.query.id
  if (directId) {
    /*
     * 必须原样传字符串，**不能 Number()**：
     * 雪花 id 是 19 位，超过 JS 安全整数（2^53）。Number('2116179739627024385')
     * 会变成 2116179739627024400，后端按这个 id 查不到，弹窗里就是 null 和空表单。
     * 实测报错：TypeError: Cannot read properties of null (reading 'customerId')
     */
    openForm('update', directId as any)
  }
  // 项目经理列要显示姓名，用户列表拉一次即可
  userList.value = (await getSimpleUserList()) || []
})
</script>

<style lang="scss" scoped>
.project-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, #17407f);
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, #8a8a9e);
  margin-top: 4px;
}

.task-item {
  padding: 12px 4px;
  border-bottom: 1px solid var(--border-base, #f0f1f6);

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
  color: var(--text-primary, #17407f);
}

.task-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, #8a8a9e);
}
</style>
