<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="device-page">
    <!-- ============ 筛选 ============ -->
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
        <el-form-item label="HA 实例" prop="instanceId">
          <el-select
            v-model="queryParams.instanceId"
            placeholder="全部"
            clearable
            class="!w-180px"
            @change="handleQuery"
          >
            <el-option v-for="i in instanceOptions" :key="i.id" :label="i.name" :value="i.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型" prop="domain">
          <el-select v-model="queryParams.domain" placeholder="全部" clearable class="!w-140px">
            <el-option v-for="d in DEVICE_DOMAINS" :key="d.value" :label="d.label" :value="d.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="区域" prop="areaName">
          <el-input
            v-model="queryParams.areaName"
            placeholder="客厅 / 主卧"
            clearable
            class="!w-140px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="可用" prop="available">
          <el-select v-model="queryParams.available" placeholder="全部" clearable class="!w-120px">
            <el-option label="在线" :value="true" />
            <el-option label="离线" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联" prop="hasProduct">
          <el-select v-model="queryParams.hasProduct" placeholder="全部" clearable class="!w-130px">
            <el-option label="已关联产品" :value="true" />
            <el-option label="未关联产品" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字" prop="keyword">
          <el-input
            v-model="queryParams.keyword"
            placeholder="显示名 / 实体 ID"
            clearable
            class="!w-180px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- ============ 统计 + 工具栏 ============ -->
    <ContentWrap>
      <el-alert
        v-if="allVirtual"
        type="warning"
        :closable="false"
        show-icon
        title="当前为本地模拟数据"
        class="mb-12px"
      >
        <template #default>
          没有已启用的真实 HA 实例，这里的设备、状态和可用性来自内置模拟器，<b>不代表真实设备状态</b>。
          请到「HA 实例」页配置真实地址后再用于客户演示。
        </template>
      </el-alert>
      <div class="stat-row">
        <div class="stat-item">
          <span class="stat-label">设备总数</span>
          <span class="stat-value">{{ stats.total }}</span>
          <span v-if="allVirtual" class="stat-sim">（模拟）</span>
        </div>
        <div class="stat-item">
          <span class="stat-label">已关联产品</span>
          <span class="stat-value ok">{{ stats.linkedCount }}</span>
        </div>
        <div class="stat-item">
          <span class="stat-label">未关联产品</span>
          <span class="stat-value warn">{{ stats.unlinkedCount }}</span>
        </div>
        <div class="domain-tags">
          <el-tag
            v-for="d in stats.domainCounts"
            :key="d.domain"
            size="small"
            effect="plain"
            class="mr-6px"
          >
            {{ domainLabel(d.domain) }} {{ d.count }}
          </el-tag>
          <span v-if="!stats.domainCounts.length" class="cell-sub">还没有设备，先点右上角「同步设备」</span>
        </div>
      </div>

      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 台设备
          <span class="sub-hint">
            列表里的状态是同步时的快照，要看实时值点右侧「刷新」
          </span>
        </div>
        <div>
          <el-button
            :disabled="selectedIds.length === 0"
            v-hasPermi="['saas:iot:device:bind']"
            @click="openBind"
          >
            <Icon icon="ep:connection" class="mr-5px" /> 批量关联（{{ selectedIds.length }}）
          </el-button>
          <el-radio-group v-model="viewMode" size="small" class="mr-10px">
            <el-radio-button value="card" title="卡片视图">
              <Icon icon="ep:grid" />
            </el-radio-button>
            <el-radio-button value="table" title="表格视图">
              <Icon icon="ep:list" />
            </el-radio-button>
          </el-radio-group>
          <el-button
            type="primary"
            :loading="syncing"
            v-hasPermi="['saas:iot:device:sync']"
            @click="handleSync"
          >
            <Icon icon="ep:refresh-right" class="mr-5px" /> 同步设备
          </el-button>
        </div>
      </div>

      <!-- ============ 卡片视图（默认，照 HA 的 tile card） ============ -->
      <div v-if="viewMode === 'card'" v-loading="loading" class="dev-grid">
        <DeviceCard
          v-for="(d, di) in list"
          :key="d.id"
          v-motion="fadeUpAt(di)"
          :device="d"
          @edit="(dev: any) => openEdit(dev.id)"
          @changed="onCardChanged"
        />
        <el-empty
          v-if="!loading && !list.length"
          class="span-all"
          description="还没有设备，点右上角「同步设备」从 HA 拉取"
        />
      </div>

      <!-- ============ 表格视图 ============ -->
      <template v-if="viewMode === 'table'">
      <el-table
        v-loading="loading"
        :data="list"
        class="saas-table"
        row-key="id"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column label="设备" min-width="230">
          <template #default="{ row }">
            <div class="cell-main">{{ row.friendlyName || '未命名实体' }}</div>
            <div class="cell-sub mono">{{ row.entityId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="实例" width="140">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.instanceName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="130">
          <template #default="{ row }">
            <span>{{ domainLabel(row.domain) }}</span>
            <div v-if="row.deviceClass" class="cell-sub">{{ row.deviceClass }}</div>
          </template>
        </el-table-column>
        <el-table-column label="位置" width="140">
          <template #default="{ row }">
            <div>{{ row.roomName || row.areaName || '—' }}</div>
            <div v-if="row.roomName && row.areaName" class="cell-sub">{{ row.areaName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="140">
          <template #default="{ row }">
            <el-tag :type="stateTagType(row.state)" effect="light" round size="small">
              {{ row.state || '未知' }}
            </el-tag>
            <el-tag v-if="row.available === false" type="danger" effect="plain" size="small" class="ml-4px">
              离线
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="关联产品" min-width="170">
          <template #default="{ row }">
            <span v-if="row.productName">{{ row.productName }}</span>
            <el-tag v-else type="warning" effect="plain" size="small">未关联</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最后同步" width="150">
          <template #default="{ row }">
            <el-tooltip
              :disabled="!row.lastChanged"
              :content="'HA last_changed：' + formatDate(row.lastChanged, 'YYYY-MM-DD HH:mm')"
              placement="top"
            >
              <span class="cell-sub">
                {{ row.lastSynced ? formatDate(row.lastSynced, 'YYYY-MM-DD HH:mm') : '从未同步' }}
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :loading="refreshingId === row.id"
              v-hasPermi="['saas:iot:device:refresh']"
              @click="handleRefresh(row)"
            >
              刷新
            </el-button>
            <el-button
              link
              type="primary"
              v-hasPermi="['saas:iot:device:update']"
              @click="openEdit(row.id)"
            >
              编辑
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
      </template>

      <!-- 卡片视图也要翻页：设备动辄几百台，只给列表翻页会让人以为卡片只有 20 个 -->
      <Pagination
        v-if="viewMode === 'card'"
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- ============ 编辑弹窗 ============ -->
    <DeviceEditForm ref="editFormRef" @success="handleEdited" />

    <!-- ============ 批量关联弹窗 ============ -->
    <el-dialog v-model="bindVisible" title="批量关联到项目" width="460px" append-to-body>
      <el-form :model="bindForm" label-width="86px">
        <el-form-item label="项目" required>
          <el-select v-model="bindForm.projectId" filterable placeholder="选择项目" class="w-full">
            <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="房间">
          <el-input v-model="bindForm.roomName" placeholder="如「主卧」，不填只挂项目" maxlength="64" />
        </el-form-item>
        <el-form-item label="设备数">
          <span>{{ selectedIds.length }} 台</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="bindLoading" @click="handleBind">确定关联</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { vMotion } from 'motion-v'
import { fadeUpAt } from '@/hooks/web/useMotionFx'
import { ref, reactive, computed, onMounted } from 'vue'
import {
  getDevicePage,
  syncDevices,
  refreshDeviceState,
  batchBindDevice,
  getDeviceStatistics,
  domainLabel,
  stateTagType,
  DEVICE_DOMAINS
} from '@/api/saas/iot/device'
import { getInstanceSimpleList } from '@/api/saas/iot/instance'
import { getProjectPage } from '@/api/saas/project'
import { hasPermission } from '@/directives/permission/hasPermi'
import { formatDate } from '@/utils/formatTime'
import DeviceEditForm from './DeviceEditForm.vue'
import DeviceCard from './DeviceCard.vue'

// 组件名要和菜单 SQL 里的 component_name 对上，否则 keep-alive 缓存不住
defineOptions({ name: 'SaasIotDevice' })

const message = useMessage()

const loading = ref(true)
// 默认卡片视图：设备页的价值是「看有哪些设备、状态如何、随手控制」，
// 表格适合批量操作，所以做成可切换而不是二选一
const viewMode = ref<'card' | 'table'>('card')
const syncing = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const selectedIds = ref<number[]>([])
const refreshingId = ref<number | undefined>(undefined)

const instanceList = ref<any[]>([])
const projectList = ref<any[]>([])
const editFormRef = ref()

/**
 * 实例查询权限：实例下拉和「是否在跑模拟器」都依赖它。
 * 没权限时不能发请求（axios 层 403 会先弹红条），所以先预判。
 */
const canQueryInstance = hasPermission(['saas:iot:instance:query'])

/** 实例清单是否真的拿到了 —— 没拿到就不能断定「全模拟」，宁可不提示也不误报 */
const instanceLoaded = ref(false)

/**
 * 全部实例都是虚拟通道（或一台实例都没配）时，页面上的设备数据来自内置模拟器。
 * 判据是 baseUrl 前缀 virtual://，和 iot_instance 里 VirtualHaClient 的通道约定一致。
 */
const allVirtual = computed(() => {
  if (!instanceLoaded.value) return false
  if (!instanceList.value.length) return true
  return instanceList.value.every((i: any) => String(i.baseUrl || '').startsWith('virtual://'))
})

/**
 * 实例下拉的选项
 *
 * 优先用实例接口返回的全量列表（需要 saas:iot:instance:query 权限）；
 * 角色只给了 saas:iot:device:query 时那个接口会 403，这时退回「当前页出现过的实例」——
 * 选项不全，但至少筛选器不是空的，不会让人以为一台实例都没有。
 */
const instanceOptions = computed(() => {
  if (instanceList.value.length) {
    return instanceList.value
  }
  const seen = new Map<number, string>()
  list.value.forEach((row) => {
    if (row.instanceId && row.instanceName && !seen.has(row.instanceId)) {
      seen.set(row.instanceId, row.instanceName)
    }
  })
  return Array.from(seen, ([id, name]) => ({ id, name }))
})

const stats = ref<{
  total: number
  linkedCount: number
  unlinkedCount: number
  domainCounts: { domain: string; count: number }[]
}>({ total: 0, linkedCount: 0, unlinkedCount: 0, domainCounts: [] })

const queryParams = reactive<any>({
  pageNo: 1,
  pageSize: 20,
  instanceId: undefined,
  domain: undefined,
  areaName: undefined,
  available: undefined,
  hasProduct: undefined,
  keyword: undefined
})

const getList = async () => {
  loading.value = true
  try {
    const data = await getDevicePage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const getStats = async () => {
  // 统计有独立权限点；没权限时连请求都不发 —— axios 层对 403 会弹红条，catch 拦不住提示
  if (!hasPermission(['saas:iot:device:statistics'])) {
    stats.value = { total: 0, linkedCount: 0, unlinkedCount: 0, domainCounts: [] }
    return
  }
  try {
    stats.value = await getDeviceStatistics()
  } catch (e) {
    // 降级成空统计，不影响列表本身
    stats.value = { total: 0, linkedCount: 0, unlinkedCount: 0, domainCounts: [] }
  }
}

const refresh = async () => {
  await Promise.all([getList(), getStats()])
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.instanceId = undefined
  queryParams.domain = undefined
  queryParams.areaName = undefined
  queryParams.available = undefined
  queryParams.hasProduct = undefined
  queryParams.keyword = undefined
  handleQuery()
}

const handleSelectionChange = (rows: any[]) => {
  selectedIds.value = rows.map((r) => r.id)
}

/**
 * 同步
 *
 * 必须指定实例：同步是「按实例拉全量 states」，不选实例就不知道该问哪台 HA。
 * 设备多的门店同步要几秒，按钮上给了 loading，避免连点重复拉。
 */
const handleSync = async () => {
  if (!queryParams.instanceId) {
    message.warning('请先在上方选择要同步的 HA 实例')
    return
  }
  syncing.value = true
  try {
    const result = await syncDevices(queryParams.instanceId)
    message.success(
      `同步完成：HA 返回 ${result.total} 个实体，新增 ${result.inserted}，更新 ${result.updated}，跳过 ${result.skipped} 个非设备实体`
    )
    await refresh()
  } finally {
    syncing.value = false
  }
}

const handleRefresh = async (row: any) => {
  refreshingId.value = row.id
  try {
    await refreshDeviceState(row.instanceId, row.entityId)
    message.success('已刷新：' + (row.friendlyName || row.entityId))
    await getList()
  } finally {
    refreshingId.value = undefined
  }
}

const openEdit = (id: number) => {
  editFormRef.value?.open(id)
}

const onCardChanged = () => {
  // 控制成功后统计里的「在线/离线」可能变化，轻量刷一次
  getStats()
}

const handleEdited = async () => {
  await refresh()
}

// ============ 批量关联 ============

const bindVisible = ref(false)
const bindLoading = ref(false)
const bindForm = reactive<any>({ projectId: undefined, roomName: '' })

const openBind = async () => {
  if (selectedIds.value.length === 0) {
    message.warning('请先勾选要关联的设备')
    return
  }
  bindForm.projectId = undefined
  bindForm.roomName = ''
  bindVisible.value = true
  // 项目下拉需要 saas:project:query：没权限就不发请求（403 会先弹红条），只在此时才拉，进页面不白拉一次
  if (projectList.value.length === 0 && hasPermission(['saas:project:query'])) {
    try {
      const data = await getProjectPage({ pageNo: 1, pageSize: 200 })
      projectList.value = data?.list || []
    } catch (e) {
      projectList.value = []
    }
  }
}

const handleBind = async () => {
  if (!bindForm.projectId) {
    message.warning('请选择要关联的项目')
    return
  }
  bindLoading.value = true
  try {
    await batchBindDevice({
      deviceIds: selectedIds.value,
      projectId: bindForm.projectId,
      roomName: bindForm.roomName || undefined
    })
    message.success(`已把 ${selectedIds.value.length} 台设备关联到项目`)
    bindVisible.value = false
    await refresh()
  } finally {
    bindLoading.value = false
  }
}

onMounted(async () => {
  /**
   * 实例下拉依赖 saas:iot:instance:query，而设备页本身只需要 saas:iot:device:query。
   * 没权限时**不要发这个请求**：axios 层遇到 403 会先弹一条「没有该操作权限」的红条再 reject，
   * 外面 catch 只能让下拉降级，红条已经弹出去了 —— 用户会以为设备页坏了。
   * 所以先用 hasPermission 预判（和 v-hasPermi 指令同一份实现），没权限直接走兜底。
   */
  await Promise.all([
    getList(),
    getStats(),
    canQueryInstance
      ? getInstanceSimpleList()
          .then((d) => {
            instanceList.value = d || []
            instanceLoaded.value = true
          })
          .catch(() => (instanceList.value = []))
      : Promise.resolve()
  ])
})
</script>

<style lang="scss" scoped>
.device-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-row {
  display: flex;
  align-items: center;
  gap: 24px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  flex-wrap: wrap;
}

.stat-item {
  display: flex;
  align-items: baseline;
  gap: 8px;

  .stat-label {
    font-size: 13px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  .stat-value {
    font-size: 20px;
    font-weight: 600;
    font-variant-numeric: tabular-nums;

    &.ok {
      color: var(--success-text);
    }

    &.warn {
      color: var(--warning-text);
    }
  }

  /* 「（模拟）」跟在数字后面，和数字同一个基线，不抢视觉重心 */
  .stat-sim {
    font-size: 12px;
    color: var(--warning-text, var(--color-palette-e6a23c));
  }
}

.domain-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  flex: 1;
  justify-content: flex-end;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 12px 0;
}

.left-hint {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }

  .sub-hint {
    margin-left: 8px;
    font-size: 12px;
    color: var(--color-palette-b0b0c0);
  }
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

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
</style>

<style scoped>
/* 卡片网格：自适应列宽，1600 宽屏下大约 4 列 */
.dev-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 12px;
  margin-top: 4px;
}
.dev-grid .span-all {
  grid-column: 1 / -1;
}
</style>
