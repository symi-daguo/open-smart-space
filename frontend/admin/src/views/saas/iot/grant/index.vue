<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="grant-page">
    <!-- 超管提示：/grant/check 返回 unrestricted 才显示，避免普通账号误以为自己是超管 -->
    <el-alert
      v-if="unrestricted"
      class="unrestricted-tip"
      type="info"
      :closable="false"
      show-icon
      title="你是管理员，默认可访问全部实例"
      description="下面的授权记录用于限制其他账号；管理员自己的访问不受这些记录约束。"
    />

    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="实例">
          <el-select
            v-model="queryParams.instanceId"
            placeholder="全部实例"
            clearable
            filterable
            class="!w-220px"
          >
            <el-option
              v-for="ins in instanceOptions"
              :key="ins.id"
              :label="ins.name"
              :value="ins.id"
            >
              <span>{{ ins.name }}</span>
              <span class="option-sub">{{ ins.projectName || '未归属项目' }}</span>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="账号">
          <el-select
            v-model="queryParams.userId"
            placeholder="全部账号"
            clearable
            filterable
            class="!w-200px"
          >
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :label="userLabel(u)"
              :value="u.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="级别">
          <el-select v-model="queryParams.grantLevel" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in GRANT_LEVEL" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="toolbar-left">
          <el-radio-group v-model="activeView" @change="handleViewChange">
            <el-radio-button value="instance">按实例</el-radio-button>
            <el-radio-button value="user">按账号</el-radio-button>
          </el-radio-group>
          <span class="sub-hint">
            {{
              activeView === 'instance'
                ? '一行 = 一台实例上的一个账号；级别可直接在表格里改'
                : '一行 = 一个账号，看它到底能进哪些实例'
            }}
          </span>
        </div>
        <div>
          <el-button type="primary" plain @click="openForm()" v-hasPermi="['saas:iot:grant:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新增授权
          </el-button>
          <el-button
            type="primary"
            @click="batchRef?.open()"
            v-hasPermi="['saas:iot:grant:batch']"
          >
            <Icon icon="ep:files" class="mr-5px" /> 批量授权
          </el-button>
        </div>
      </div>

      <!-- ============ 按实例 ============ -->
      <template v-if="activeView === 'instance'">
        <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
          <el-table-column label="实例" min-width="210">
            <template #default="{ row }">
              <div class="cell-main">{{ row.instanceName || '实例 #' + row.instanceId }}</div>
              <div class="cell-sub">{{ row.projectName || '未归属项目' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="授权账号" min-width="160">
            <template #default="{ row }">
              <div class="cell-main">{{ row.userNickname || row.userName || '—' }}</div>
              <div class="cell-sub">{{ row.userName || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="级别" width="150" align="center">
            <template #default="{ row }">
              <el-select
                :model-value="row.grantLevel"
                size="small"
                :class="['level-select', 'level-' + (row.grantLevel || 1)]"
                :disabled="!canUpdate || levelSavingId === row.id"
                @change="(val: number) => handleLevelChange(row, val)"
              >
                <el-option
                  v-for="(v, k) in GRANT_LEVEL"
                  :key="k"
                  :label="v.label"
                  :value="Number(k)"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="到期时间" width="190" align="center">
            <template #default="{ row }">
              <template v-if="row.expireTime">
                <span :class="row.expired ? 'expired-text' : 'tabular-nums'">
                  {{ formatDate(row.expireTime, 'YYYY-MM-DD HH:mm') }}
                </span>
                <el-tag v-if="row.expired" type="danger" size="small" effect="plain" class="ml-6px">
                  已过期
                </el-tag>
              </template>
              <span v-else class="muted">长期有效</span>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <span :class="row.remark ? '' : 'muted'">{{ row.remark || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" align="center" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openForm(row)"
                v-hasPermi="['saas:iot:grant:update']"
              >
                编辑
              </el-button>
              <el-button
                link
                type="danger"
                @click="handleDelete(row)"
                v-hasPermi="['saas:iot:grant:delete']"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
<TableEmptyState>
            <el-empty description="还没有授权记录，点右上角「新增授权」或「批量授权」开始分配" />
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

      <!-- ============ 按账号 ============ -->
      <template v-else>
        <el-table v-loading="loading" :data="pagedUserRows" class="saas-table" row-key="userId">
          <el-table-column label="账号" min-width="170">
            <template #default="{ row }">
              <div class="cell-main">{{ row.nickname }}</div>
              <div class="cell-sub">{{ row.username }}</div>
            </template>
          </el-table-column>
          <el-table-column label="可访问实例" width="110" align="center">
            <template #default="{ row }">
              <b class="tabular-nums">{{ row.count }}</b> 个
            </template>
          </el-table-column>
          <el-table-column label="实例列表" min-width="330">
            <template #default="{ row }">
              <el-tag
                v-for="item in row.items.slice(0, 3)"
                :key="item.instanceId"
                :type="levelOf(item.grantLevel).type"
                size="small"
                effect="plain"
                class="instance-tag"
              >
                {{ item.instanceName || '实例 #' + item.instanceId }}
              </el-tag>
              <span v-if="row.count > 3" class="more-hint">还有 {{ row.count - 3 }} 个</span>
            </template>
          </el-table-column>
          <el-table-column label="最高级别" width="120" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.maxLevel > 0" :type="levelOf(row.maxLevel).type" effect="light" round>
                {{ levelOf(row.maxLevel).label }}
              </el-tag>
              <span v-else class="muted">全部过期</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110" align="center" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">查看详情</el-button>
            </template>
          </el-table-column>
          <template #empty>
<TableEmptyState>
            <el-empty description="没有符合条件的授权记录" />
          </TableEmptyState>
</template>
        </el-table>

        <Pagination
          :total="userRows.length"
          v-model:page="userPageNo"
          v-model:limit="userPageSize"
        />
      </template>
    </ContentWrap>

    <!-- 新增 / 编辑 -->
    <GrantForm ref="formRef" @success="refresh" />

    <!-- 批量授权 -->
    <GrantBatchDialog ref="batchRef" @success="refresh" />

    <!-- 账号详情 -->
    <el-dialog v-model="detailVisible" :title="detailTitle" width="760px" append-to-body>
      <el-table :data="detailItems" size="small" max-height="420">
        <el-table-column label="实例" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.instanceName || '实例 #' + row.instanceId }}</div>
            <div class="cell-sub">{{ row.projectName || '未归属项目' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="级别" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="levelOf(row.grantLevel).type" effect="light" round>
              {{ levelOf(row.grantLevel).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="到期时间" width="180" align="center">
          <template #default="{ row }">
            <template v-if="row.expireTime">
              <span :class="row.expired ? 'expired-text' : ''">
                {{ formatDate(row.expireTime, 'YYYY-MM-DD HH:mm') }}
              </span>
              <el-tag v-if="row.expired" type="danger" size="small" effect="plain" class="ml-6px">
                已过期
              </el-tag>
            </template>
            <span v-else class="muted">长期有效</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">
            <span :class="row.remark ? '' : 'muted'">{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { hasPermission } from '@/directives/permission/hasPermi'
import {
  GRANT_LEVEL,
  levelOf,
  getGrantPage,
  updateGrant,
  deleteGrant,
  checkGrant,
  type GrantVO
} from '@/api/saas/iot/grant'
import { getInstanceSimpleList, type HaInstanceVO } from '@/api/saas/iot/instance'
import { getSimpleUserList } from '@/api/system/user'
import GrantForm from './GrantForm.vue'
import GrantBatchDialog from './GrantBatchDialog.vue'

defineOptions({ name: 'SaasIotGrant' })

useTitle('实例授权')

const message = useMessage()

/** 一页最多拉多少条授权去做「按账号」聚合；后端没有分组接口，只能前端归并 */
const GROUP_PAGE_SIZE = 200
/** 聚合时最多翻这么多页，避免 total 异常时死循环 */
const GROUP_MAX_PAGE = 10

const loading = ref(true)
const activeView = ref<'instance' | 'user'>('instance')
const list = ref<GrantVO[]>([])
const total = ref(0)
const allGrants = ref<GrantVO[]>([])
/** 「按账号」视图是前端分组后的数据，分页只能在前端做 */
const userPageNo = ref(1)
const userPageSize = ref(20)
const unrestricted = ref(false)
const levelSavingId = ref<number>()
const canUpdate = hasPermission(['saas:iot:grant:update'])
/** /grant/check 挂的是 grant:mine，没这个权限就别发请求 */
const canCheckMine = hasPermission(['saas:iot:grant:mine'])

const formRef = ref<InstanceType<typeof GrantForm>>()
const batchRef = ref<InstanceType<typeof GrantBatchDialog>>()

const instanceOptions = ref<HaInstanceVO[]>([])
const userOptions = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  instanceId: undefined as number | undefined,
  userId: undefined as number | undefined,
  grantLevel: undefined as number | undefined
})

// ============ 数据加载 ============

/** 只把有值的筛选条件带上，空串会被后端当成「等于空」 */
const buildFilter = () => {
  const filter: Record<string, any> = {}
  if (queryParams.instanceId) filter.instanceId = queryParams.instanceId
  if (queryParams.userId) filter.userId = queryParams.userId
  if (queryParams.grantLevel) filter.grantLevel = queryParams.grantLevel
  return filter
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getGrantPage({
      ...buildFilter(),
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize
    })
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

/**
 * 「按账号」视图要拿到全部记录才能正确统计每个账号的实例数，
 * 这里按页捞到 total 为止（上限 GROUP_MAX_PAGE 页）。
 */
const loadUserRows = async () => {
  loading.value = true
  try {
    const filter = buildFilter()
    const collected: GrantVO[] = []
    let pageNo = 1
    let expected = 0
    while (pageNo <= GROUP_MAX_PAGE) {
      const data = await getGrantPage({ ...filter, pageNo, pageSize: GROUP_PAGE_SIZE })
      const rows: GrantVO[] = data.list || []
      expected = data.total || 0
      collected.push(...rows)
      if (!rows.length || collected.length >= expected) break
      pageNo++
    }
    allGrants.value = collected
    userPageNo.value = 1
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  refresh()
}

const resetQuery = () => {
  queryParams.instanceId = undefined
  queryParams.userId = undefined
  queryParams.grantLevel = undefined
  handleQuery()
}

const refresh = () => {
  if (activeView.value === 'instance') {
    getList()
  } else {
    loadUserRows()
  }
}

const handleViewChange = () => {
  queryParams.pageNo = 1
  refresh()
}

// ============ 下拉数据 ============

const userLabel = (u: any) => (u.nickname ? `${u.nickname}（${u.username}）` : u.username)

const loadOptions = async () => {
  // 下拉只是筛选辅助，任一失败都不该挡住列表展示
  const [instances, users] = await Promise.all([
    getInstanceSimpleList().catch(() => []),
    getSimpleUserList().catch(() => [])
  ])
  instanceOptions.value = instances || []
  userOptions.value = users || []
}

/**
 * 超管探测：check 接口必须带 instanceId，且它走的是 grant:mine 权限 ——
 * 只有 grant:query 的角色调它会被 403，所以先判断权限再发请求，
 * 否则每次进页面都弹一条「没有权限」的错误提示。
 */
const loadUnrestricted = async () => {
  if (!canCheckMine) return
  const targetId = queryParams.instanceId || instanceOptions.value[0]?.id
  if (!targetId) return
  try {
    const res = await checkGrant(targetId)
    unrestricted.value = !!res?.unrestricted
  } catch (e) {
    unrestricted.value = false
  }
}

// ============ 行内改级别 ============

const handleLevelChange = async (row: GrantVO, level: number) => {
  levelSavingId.value = row.id
  try {
    // 实例/账号不允许在这里改，只提交当前行已有的值
    await updateGrant({
      id: row.id,
      grantLevel: level,
      expireTime: row.expireTime,
      remark: row.remark
    })
    row.grantLevel = level
    row.grantLevelName = levelOf(level).label
    message.success(`已改为「${levelOf(level).label}」`)
  } finally {
    levelSavingId.value = undefined
  }
}

// ============ 新增 / 编辑 / 删除 ============

const openForm = (row?: GrantVO) => {
  formRef.value?.open(row)
}

const handleDelete = async (row: GrantVO) => {
  await message.delConfirm(
    `确定收回「${row.userNickname || row.userName}」对「${row.instanceName || '实例 #' + row.instanceId}」的授权吗？`
  )
  await deleteGrant(row.id!)
  message.success('已收回授权')
  refresh()
}

// ============ 按账号聚合 ============

interface UserGrantRow {
  userId: number
  nickname: string
  username: string
  count: number
  maxLevel: number
  items: GrantVO[]
}

const userRows = computed<UserGrantRow[]>(() => {
  const map = new Map<number, UserGrantRow>()
  allGrants.value.forEach((g) => {
    const userId = g.userId as number
    if (!userId) return
    let row = map.get(userId)
    if (!row) {
      row = {
        userId,
        nickname: g.userNickname || g.userName || `账号 #${userId}`,
        username: g.userName || '—',
        count: 0,
        maxLevel: 0,
        items: []
      }
      map.set(userId, row)
    }
    row.count++
    row.items.push(g)
    // 过期的不算进「最高级别」，否则老板会以为某个账号还能管理
    if (!g.expired) {
      row.maxLevel = Math.max(row.maxLevel, g.grantLevel || 0)
    }
  })
  return [...map.values()].sort((a, b) => b.maxLevel - a.maxLevel || b.count - a.count)
})

const pagedUserRows = computed(() => {
  const start = (userPageNo.value - 1) * userPageSize.value
  return userRows.value.slice(start, start + userPageSize.value)
})

// ============ 账号详情 ============

const detailVisible = ref(false)
const detailRow = ref<UserGrantRow>()

const detailTitle = computed(() =>
  detailRow.value ? `${detailRow.value.nickname} 的实例权限` : '账号权限'
)

const detailItems = computed(() =>
  (detailRow.value?.items || [])
    .slice()
    .sort((a, b) => (b.grantLevel || 0) - (a.grantLevel || 0))
)

const openDetail = (row: UserGrantRow) => {
  detailRow.value = row
  detailVisible.value = true
}

onMounted(async () => {
  await loadOptions()
  await Promise.all([refresh(), loadUnrestricted()])
})
</script>

<style lang="scss" scoped>
.grant-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.unrestricted-tip {
  border-radius: 8px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 12px;
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.sub-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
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

.muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.expired-text {
  color: var(--danger-text);
  font-variant-numeric: tabular-nums;
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}

/* 行内级别用 select 改，但保留「灰/橙/红」的语义色，扫表时仍然一眼分得出 */
.level-select {
  width: 100px;

  :deep(.el-select__selected-item) {
    font-weight: 600;
  }
}

.level-1 :deep(.el-select__selected-item) {
  color: var(--text-secondary);
}

.level-2 :deep(.el-select__selected-item) {
  color: var(--color-palette-d97706);
}

.level-3 :deep(.el-select__selected-item) {
  color: var(--danger-text);
}

.instance-tag {
  margin: 0 8px 4px 0;
}

.more-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.ml-6px {
  margin-left: 8px;
}

.option-sub {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
