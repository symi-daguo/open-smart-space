<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="customer-page">
    <!-- 顶部统计条：让老板一眼看到客户结构，不用去报表页 -->
    <div class="stat-row">
      <div
        v-for="s in statCards"
        :key="s.key"
        class="stat-card"
        :class="{
          'is-active':
            queryParams.status === s.value ||
            (s.key === 'mine' && !!queryParams.ownerId && queryParams.ownerId === userStore.getUser?.id)
        }"
        @click="handleStatClick(s.value)"
      >
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.count }}</div>
        <div class="stat-bar" :style="{ background: s.color }"></div>
      </div>
    </div>

    <ContentWrap>
      <!-- 搜索工作栏 -->
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
        <el-form-item label="客户姓名" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="姓名 / 联系人"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="联系电话" prop="phone">
          <el-input
            v-model="queryParams.phone"
            placeholder="手机号片段"
            clearable
            class="!w-180px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目名称" prop="projectName">
          <el-input
            v-model="queryParams.projectName"
            placeholder="小区 / 楼盘"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-150px">
            <el-option
              v-for="(v, k) in CUSTOMER_STATUS"
              :key="k"
              :label="v.label"
              :value="Number(k)"
            />
          </el-select>
        </el-form-item>
        <!-- 归属人筛选：换业务员、看某个人的盘时用；不选=全部 -->
        <el-form-item label="归属人" prop="ownerId">
          <el-select
            v-model="queryParams.ownerId"
            placeholder="全部"
            clearable
            filterable
            class="!w-160px"
          >
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :label="u.nickname || u.username"
              :value="u.id"
            />
          </el-select>
        </el-form-item>
        <!-- 动态筛选区：由「搜索字段」配置页决定有哪些条件（见 CustomerDynamicFilter） -->
        <CustomerDynamicFilter ref="dynamicFilterRef" @change="handleDynamicChange" />
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm('create')"
            v-hasPermi="['saas:customer:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增客户
          </el-button>
          <el-button
            type="primary"
            plain
            @click="handleImport"
            v-hasPermi="['saas:customer:import']"
          >
            <Icon icon="ep:upload" class="mr-5px" /> 导入
          </el-button>
          <!-- 导出带当前筛选条件：导的是「筛选后的结果」，不是全库 -->
          <el-button
            type="success"
            plain
            :loading="exportLoading"
            @click="handleExport"
            v-hasPermi="['saas:customer:export']"
          >
            <Icon icon="ep:download" class="mr-5px" /> 导出
          </el-button>
          <el-button plain @click="goPool" v-hasPermi="['saas:customer:pool:query']">
            <Icon icon="ep:files" class="mr-5px" /> 客户池
          </el-button>
          <el-button plain @click="statVisible = true" v-hasPermi="['saas:customer:query']">
            <Icon icon="ep:data-analysis" class="mr-5px" /> 丢单分析
          </el-button>
          <el-button
            plain
            :type="overdueCount > 0 ? 'danger' : 'primary'"
            @click="overdueVisible = true"
            v-hasPermi="['saas:customer:query']"
          >
            <Icon icon="ep:alarm-clock" class="mr-5px" />
            超期跟进<el-badge v-if="overdueCount > 0" :value="overdueCount" class="ml-5px" />
          </el-button>
          <el-button
            type="danger"
            plain
            :disabled="selectedIds.length === 0"
            @click="handleDeleteBatch"
            v-hasPermi="['saas:customer:delete']"
          >
            <Icon icon="ep:delete" class="mr-5px" /> 批量删除
          </el-button>
        </el-form-item>
      </el-form>

      <!-- 批量操作条：只在选中行时出现，避免平时占一整行 -->
      <div v-if="selectedIds.length > 0" class="batch-bar">
        <span class="batch-txt">已选 {{ selectedIds.length }} 个客户</span>
        <el-button
          type="primary"
          plain
          size="small"
          @click="openAssign"
          v-hasPermi="['saas:customer:pool:assign']"
        >
          <Icon icon="ep:user" class="mr-5px" /> 分配
        </el-button>
        <el-button
          type="warning"
          plain
          size="small"
          @click="handleRelease"
          v-hasPermi="['saas:customer:pool:release']"
        >
          <Icon icon="ep:back" class="mr-5px" /> 退回公海
        </el-button>
      </div>
    </ContentWrap>

    <ContentWrap>
      <el-table
        v-loading="loading"
        :data="list"
        class="saas-table"
        row-key="id"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="46" :selectable="() => true" />
        <el-table-column label="客户" min-width="150">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div class="cell-sub">{{ row.customerNo }}<span v-if="row.companyName"> · {{ row.companyName }}</span></div>
          </template>
        </el-table-column>
        <el-table-column label="项目名称" prop="projectName" min-width="170" show-overflow-tooltip />
        <el-table-column label="联系电话" prop="phone" min-width="120" class-name="tabular-nums" />
        <el-table-column label="状态" min-width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="CUSTOMER_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ CUSTOMER_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="丢单原因" min-width="100" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.lostReason" type="danger" effect="plain" round size="small">
              {{ lostReasonLabel(row.lostReason) }}
            </el-tag>
            <span v-else class="cell-sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="归属人" min-width="100">
          <template #default="{ row }">
            <span v-if="row.ownerName">{{ row.ownerName }}</span>
            <span v-else class="cell-sub">未分配</span>
          </template>
        </el-table-column>
        <el-table-column label="客户池" min-width="92" align="center">
          <template #default="{ row }">
            <el-tag
              :type="CUSTOMER_POOL_STATUS[row.poolStatus]?.type || 'info'"
              effect="plain"
              round
              size="small"
            >
              {{ CUSTOMER_POOL_STATUS[row.poolStatus]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="面积 / 户型" min-width="120">
          <template #default="{ row }">
            <span class="tabular-nums">{{ row.areaSize != null ? Number(row.areaSize).toFixed(2) : '-' }}</span>
            <span class="unit-txt">㎡</span>
            <span v-if="row.houseType" class="house-txt">{{ row.houseType }}</span>
          </template>
        </el-table-column>
        <el-table-column label="施工阶段" prop="stage" min-width="96" />
        <el-table-column label="下次跟进" min-width="160" class-name="tabular-nums">
          <template #default="{ row }">
            <template v-if="row.nextFollowTime">
              <span :class="{ 'text-danger': isRowOverdue(row) }">
                {{ formatDate(row.nextFollowTime, 'YYYY-MM-DD HH:mm') }}
              </span>
              <el-tag v-if="isRowOverdue(row)" type="danger" effect="light" round size="small" class="ml-5px">
                已超期
              </el-tag>
            </template>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openOverview(row)" v-hasPermi="['saas:customer:query']">
              全景
            </el-button>
            <el-button
              link
              type="primary"
              @click="openFollow(row)"
              v-hasPermi="['saas:customer:query']"
            >
              跟进
            </el-button>
            <el-button
              link
              type="primary"
              @click="openForm('update', row.id)"
              v-hasPermi="['saas:customer:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status !== 4"
              link
              type="warning"
              @click="openLose(row)"
              v-hasPermi="['saas:customer:update']"
            >
              流失
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row.id, row.name)"
              v-hasPermi="['saas:customer:delete']"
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

    <!-- 分配弹窗：把勾选的客户交给某个业务员 -->
    <el-dialog v-model="assignVisible" title="分配客户" width="420px">
      <el-form label-width="86px">
        <el-form-item label="已选客户">{{ selectedIds.length }} 个</el-form-item>
        <el-form-item label="分配给">
          <el-select v-model="assignOwnerId" placeholder="选择业务员" filterable class="!w-full">
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :label="u.nickname || u.username"
              :value="u.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" :loading="assigning" @click="handleAssign">确定</el-button>
      </template>
    </el-dialog>

    <!-- 客户全景抽屉：跨模块聚合方案 / 合同 / 项目 / 售后 / 设备 -->
    <CustomerOverviewDrawer v-model:visible="overviewVisible" :customer-id="overviewCustomerId" />

    <!-- 跟进记录抽屉：时间线 + 新增跟进 -->
    <FollowRecordsDrawer
      v-model:visible="followVisible"
      :customer-id="followCustomerId"
      :customer-name="followCustomerName"
      @refresh="refreshAfterChange"
    />

    <!-- 标记流失弹窗：选择丢单原因 + 补充说明 -->
    <LoseCustomerDialog
      v-model:visible="loseVisible"
      :customer-id="loseCustomerRow?.id"
      :customer-name="loseCustomerRow?.name"
      @refresh="refreshAfterChange"
    />

    <!-- 丢单原因分析 -->
    <LostReasonStatDialog v-model:visible="statVisible" />

    <!-- 超期未跟进客户列表 -->
    <OverdueCustomersDialog v-model:visible="overdueVisible" />

    <!-- 表单弹窗：新增 / 修改 -->
    <CustomerForm ref="formRef" @success="getList" />
    <!-- 批量导入弹窗：选文件 → 预检 → 导入结果 -->
    <CustomerImportDialog ref="importDialogRef" @success="handleImportSuccess" />
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import download from '@/utils/download'
import {
  CUSTOMER_STATUS,
  CUSTOMER_POOL_STATUS,
  lostReasonLabel,
  getCustomerPage,
  deleteCustomer,
  deleteCustomerList,
  getCustomerPoolStat,
  assignCustomers,
  releaseCustomers,
  exportCustomer,
  getOverdueCustomers,
  type CustomerPoolStatVO,
  type CustomerVO
} from '@/api/saas/customer'
import { getSimpleUserList } from '@/api/system/user'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import CustomerForm from './CustomerForm.vue'
import CustomerImportDialog from './CustomerImportDialog.vue'
import CustomerOverviewDrawer from './CustomerOverviewDrawer.vue'
import CustomerDynamicFilter from './components/CustomerDynamicFilter.vue'
import FollowRecordsDrawer from './components/FollowRecordsDrawer.vue'
import LoseCustomerDialog from './components/LoseCustomerDialog.vue'
import LostReasonStatDialog from './components/LostReasonStatDialog.vue'
import OverdueCustomersDialog from './components/OverdueCustomersDialog.vue'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SaasCustomer' })

const message = useMessage()
const { t } = useI18n()
const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

// 统计卡里「公海 / 我的客户」这两张不是状态筛选，用负数当哨兵值区分点击行为
const CARD_POOL = -1
const CARD_MINE = -2
// 客户池权限：无权限的账号既不显示这两张卡，也不去请求 /pool/stat
const canPool = checkPermi(['saas:customer:pool:query'])

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const selectedIds = ref<number[]>([])
const formRef = ref()
const importDialogRef = ref()
// 客户全景抽屉
const overviewVisible = ref(false)
const overviewCustomerId = ref<number>()

// 跟进记录抽屉
const followVisible = ref(false)
const followCustomerId = ref<number>()
const followCustomerName = ref('')

// 标记流失弹窗
const loseVisible = ref(false)
const loseCustomerRow = ref<CustomerVO>()

// 丢单原因分析 / 超期未跟进弹窗
const statVisible = ref(false)
const overdueVisible = ref(false)
const overdueCount = ref(0)

const openOverview = (row: any) => {
  overviewCustomerId.value = row.id
  overviewVisible.value = true
}

// ============ 跟进记录 / 标记流失 / 丢单分析 / 超期跟进 ============

const openFollow = (row: CustomerVO) => {
  followCustomerId.value = row.id
  followCustomerName.value = row.name
  followVisible.value = true
}

const openLose = (row: CustomerVO) => {
  loseCustomerRow.value = row
  loseVisible.value = true
}

/** 跟进 / 流失操作后刷新列表与相关计数 */
const refreshAfterChange = async () => {
  await getList()
  getStat()
  getOverdueCount()
}

const getOverdueCount = async () => {
  if (!checkPermi(['saas:customer:query'])) return
  try {
    const list = await getOverdueCustomers(100)
    overdueCount.value = (list || []).length
  } catch {
    overdueCount.value = 0
  }
}
const exportLoading = ref(false)

// ============ 搜索字段（动态筛选） ============
const dynamicFilterRef = ref<InstanceType<typeof CustomerDynamicFilter>>()
/**
 * 上一次生效的动态筛选参数键
 *
 * 必须记下来：动态条件的键是「配置出来的」，数量与名字都不固定。
 * 不记录的话，用户取消某个筛选后那个键会永远留在 queryParams 里，
 * 表现为「条件已经清空了，列表还是只显示那几条」—— 最难查的一类 bug。
 */
const dynamicKeys = ref<string[]>([])

// 客户池统计：全租户口径，翻页不变
const poolStat = ref<CustomerPoolStatVO>({
  poolCount: 0,
  privateCount: 0,
  myCount: 0,
  unassignedToday: 0
})

// 业务员下拉（分配 / 归属人筛选共用）
const userOptions = ref<any[]>([])
const assignVisible = ref(false)
const assignOwnerId = ref<number>()
const assigning = ref(false)

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined,
  phone: undefined,
  projectName: undefined,
  status: undefined as number | undefined,
  ownerId: undefined as number | undefined
})

// 顶部统计：状态分布从当前页数据算（避免 4 个数字打 4 个接口），
// 公海 / 我的客户走 /pool/stat，是全租户口径 —— 两个口径混在一起会误读，
// 所以前四张卡的标签里明确写了「本页」。
const statCards = computed(() => {
  const all = list.value
  const by = (s: number) => all.filter((x) => x.status === s).length
  const cards = [
    { key: 'all', label: '本页合计', value: undefined, count: all.length, color: `linear-gradient(90deg,${PALETTE['2157ac']},${PALETTE['2e6bd6']})` },
    { key: 's1', label: '资源客户', value: 1, count: by(1), color: PALETTE['8a8a9e'] },
    { key: 's2', label: '意向客户', value: 2, count: by(2), color: PALETTE['f59e0b'] },
    { key: 's3', label: '签约客户', value: 3, count: by(3), color: PALETTE['0fa99a'] }
  ]
  if (canPool) {
    cards.push(
      { key: 'pool', label: '公海客户', value: CARD_POOL, count: poolStat.value.poolCount ?? 0, color: PALETTE['8a8a9e'] },
      { key: 'mine', label: '我的客户', value: CARD_MINE, count: poolStat.value.myCount ?? 0, color: PALETTE['0fa99a'] }
    )
  }
  return cards
})

const isOverdue = (time?: string) => {
  if (!time) return false
  return new Date(time).getTime() < Date.now()
}

/** 超期未跟进：有下次跟进时间且已过期，且客户不是流失状态 */
const isRowOverdue = (row: CustomerVO) => row.status !== 4 && isOverdue(row.nextFollowTime)

const getList = async () => {
  loading.value = true
  try {
    const data = await getCustomerPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const getStat = async () => {
  // 没客户池权限的账号（比如只做录入的内勤）不该去打这个接口，
  // 否则每次进页面都会弹一个 403 报错 —— 统计卡对他来说也没意义
  if (!checkPermi(['saas:customer:pool:query'])) return
  poolStat.value = (await getCustomerPoolStat().catch(() => poolStat.value)) || poolStat.value
}

const getUsers = async () => {
  userOptions.value = (await getSimpleUserList().catch(() => [])) || []
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
  getStat()
}

const resetQuery = () => {
  queryParams.name = undefined
  queryParams.phone = undefined
  queryParams.projectName = undefined
  queryParams.status = undefined
  queryParams.ownerId = undefined
  // 动态筛选区自己清空输入，父页面负责把上一次带进来的键从 queryParams 里删掉
  dynamicFilterRef.value?.reset()
  for (const key of dynamicKeys.value) {
    // 用 Reflect 而不是 delete：动态键不在 queryParams 的静态类型里，
    // delete 会被 TS 的索引签名检查拦下（Reflect.deleteProperty 接受任意 PropertyKey）
    Reflect.deleteProperty(queryParams, key)
  }
  dynamicKeys.value = []
  handleQuery()
}

/**
 * 动态筛选条件变化
 *
 * 先删旧键再合并新键：搜索字段是配置出来的，用户可能在两次搜索之间
 * 把某个条件清空（或管理员刚停用了某个筛选维度），
 * 只做 Object.assign 会把旧值留在 queryParams 里，导致「条件没了但结果还是旧的」。
 */
const handleDynamicChange = (params: Record<string, any>) => {
  for (const key of dynamicKeys.value) {
    Reflect.deleteProperty(queryParams, key)
  }
  Object.assign(queryParams, params)
  dynamicKeys.value = Object.keys(params)
  handleQuery()
}

const handleStatClick = (status?: number) => {
  // 公海卡：直接进客户池页；我的客户卡：把列表筛成自己的
  if (status === CARD_POOL) {
    goPool()
    return
  }
  if (status === CARD_MINE) {
    const me = userStore.getUser?.id
    queryParams.ownerId = queryParams.ownerId === me ? undefined : me
    handleQuery()
    return
  }
  queryParams.status = queryParams.status === status ? undefined : status
  handleQuery()
}

const goPool = () => {
  router.push({ name: 'SaasCustomerPool' })
}

const handleSelectionChange = (rows: any[]) => {
  selectedIds.value = rows.map((r) => r.id)
}

const openForm = (type: string, id?: number | string) => {
  formRef.value.open(type, id)
}

// ============ 批量导入 / 导出 ============
/** 打开导入弹窗（选文件 → 预检 → 导入结果 三步都在弹窗内完成） */
const handleImport = () => {
  importDialogRef.value.open()
}

/** 导入成功后刷新列表与统计：导入的客户归属当前登录人，会影响「我的客户」那张卡 */
const handleImportSuccess = () => {
  getList()
  getStat()
}

/** 导出：只带筛选条件，导的是「筛选后的结果」而不是全库 */
const handleExport = async () => {
  try {
    exportLoading.value = true
    const filters = {
      name: queryParams.name,
      phone: queryParams.phone,
      projectName: queryParams.projectName,
      status: queryParams.status,
      ownerId: queryParams.ownerId
    }
    const data = await exportCustomer(filters)
    const now = new Date()
    const date = formatDate(now, 'YYYYMMDD')
    download.excel(data as unknown as Blob, `客户_${date}.csv`)
  } finally {
    exportLoading.value = false
  }
}

const handleDelete = async (id: number, name: string) => {
  // 删除确认带上对象名，避免误删（参考对象没做，这是实际痛点）
  // 文案不能写「可在回收站恢复」：客户模块没有回收站，也没有「已删除」筛选，
  // 逻辑删除只对 DBA 可见，对用户就是删了就没了。
  await message.delConfirm(`确定删除客户「${name}」吗？删除后不可恢复。`)
  await deleteCustomer(id)
  message.success(t('common.delSuccess'))
  await getList()
  getStat()
}

const handleDeleteBatch = async () => {
  await message.delConfirm(
    `确定删除选中的 ${selectedIds.value.length} 个客户吗？删除后不可恢复。`
  )
  await deleteCustomerList(selectedIds.value)
  message.success(t('common.delSuccess'))
  await getList()
  getStat()
}

// ============ 批量分配 / 退回公海 ============
const openAssign = () => {
  if (selectedIds.value.length === 0) {
    message.warning('请先勾选客户')
    return
  }
  assignOwnerId.value = undefined
  assignVisible.value = true
}

const handleAssign = async () => {
  if (!assignOwnerId.value) {
    message.warning('请选择要分配给谁')
    return
  }
  assigning.value = true
  try {
    const result = await assignCustomers(selectedIds.value, assignOwnerId.value)
    showBatchResult(result, '分配')
    assignVisible.value = false
    await getList()
    getStat()
  } finally {
    assigning.value = false
  }
}

const handleRelease = async () => {
  await message.confirm(
    `确定把选中的 ${selectedIds.value.length} 个客户退回公海吗？退回后其他业务员可以捞取。`
  )
  const result = await releaseCustomers(selectedIds.value)
  showBatchResult(result, '退回')
  await getList()
  getStat()
}

/**
 * 批量结果提示
 *
 * 批量接口不做整批回滚：勾 10 条成功 7 条是正常结果，
 * 必须把失败的逐条原因告诉业务员，否则他会以为全成功了。
 */
const showBatchResult = (result: any, action: string) => {
  if (!result) {
    message.success(`${action}完成`)
    return
  }
  if (result.failed > 0) {
    const first = (result.details || []).slice(0, 3).join('；')
    message.warning(`${action}成功 ${result.success} 条，失败 ${result.failed} 条：${first}`)
  } else {
    message.success(`${action}成功 ${result.success} 条`)
  }
  selectedIds.value = []
}

onMounted(async () => {
  // 工作台待办「待跟进客户」直达：?status=2 落地即筛选
  if (route.query.status != null && route.query.status !== '') {
    queryParams.status = Number(route.query.status)
  }
  await getList()
  // 支持 `/customer/customer?id=xxx` 直达某条客户（来源：工作台日历的预约/跟进事件）
  const directId = route.query.id
  if (directId) {
    // 同上：雪花 id 超过 JS 安全整数，Number() 会丢精度导致查不到记录
    openForm('update', directId as any)
  }
  getStat()
  getUsers()
  getOverdueCount()
})
</script>

<style lang="scss" scoped>
.customer-page {
  /* 内容区纵向节奏：24px，与全站一致 */
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ============ 顶部统计条 ============ */
.stat-row {
  display: grid;
  /* 宽屏四列，窄屏自动折行——不用媒体查询也能响应 */
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  /* 和全站统一 12px（原来 16，比其他地方都宽） */
  gap: 12px;
}

.stat-card {
  position: relative;
  padding: 16px 24px 16px;
  background: var(--container-bg, var(--color-palette-ffffff));
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  /* 卡片统一 8px 圆角（规范 4/8/12/999，卡层级用 8） */
  border-radius: 8px;
  cursor: pointer;
  overflow: hidden;
  transition: box-shadow 0.2s ease, transform 0.2s ease;

  &:hover {
    box-shadow: 0 4px 16px rgba(28, 27, 46, 0.08);
    transform: translateY(-1px);
  }

  &.is-active {
    border-color: var(--brand-primary, var(--color-palette-2157ac));
    box-shadow: 0 0 0 2px rgba(33, 87, 172, 0.12);
  }
}

.stat-label {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-bottom: 8px;
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.stat-bar {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  border-radius: 12px 0 0 12px;
}

/* ============ 批量操作条 ============ */
.batch-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  padding: 8px 12px;
  background: var(--surface-subtle);
  border-radius: 8px;
}

.batch-txt {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

/* ============ 表格内的两行单元格 ============ */
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.text-warning {
  /* 颜色由全局 .text-success/.text-warning/.text-danger 统一提供（brand.css） */
  font-weight: 500;
}

.unit-txt {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-left: 4px;
}

.house-txt {
  display: inline-block;
  margin-left: 8px;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  background: var(--surface-subtle);
  border: 1px solid var(--border-subtle);
  border-radius: 4px;
  padding: 0 4px;
}
</style>
