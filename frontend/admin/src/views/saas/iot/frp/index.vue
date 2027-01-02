<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="frp-page">
    <!-- 总览 -->
    <div class="stat-row">
      <div class="stat-card">
        <div class="stat-card__label">走 frp 的 HA</div>
        <div class="stat-card__value">{{ overview.totalCount || 0 }}</div>
        <div class="stat-card__hint">已启用隧道的实例数</div>
      </div>
      <div class="stat-card stat-card--ok">
        <div class="stat-card__label">隧道在线</div>
        <div class="stat-card__value">{{ overview.onlineCount || 0 }}</div>
        <div class="stat-card__hint">最近一次探活能访问到 HA</div>
      </div>
      <div class="stat-card stat-card--bad">
        <div class="stat-card__label">隧道断开</div>
        <div class="stat-card__value">{{ overview.disconnectedCount || 0 }}</div>
        <div class="stat-card__hint">多为 frpc 没启动或端口未放行</div>
      </div>
      <div class="stat-card stat-card--warn">
        <div class="stat-card__label">未探活</div>
        <div class="stat-card__value">{{ overview.notConfiguredCount || 0 }}</div>
        <div class="stat-card__hint">配置已生成，还没点刷新状态</div>
      </div>
    </div>

    <!-- 服务端列表 -->
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
        <el-form-item label="服务端" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="名称关键字"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option v-for="(v, k) in FRP_SERVER_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm()" v-hasPermi="['saas:iot:frp:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新增服务端
          </el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="服务端" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div class="cell-sub">{{ row.remark || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="连接地址" min-width="220">
          <template #default="{ row }">
            <div class="cell-main mono">{{ row.serverAddr }}:{{ row.serverPort }}</div>
            <div class="cell-sub">
              dashboard {{ row.dashboardPort || '未配置' }} · token
              {{ row.authTokenConfigured ? row.authToken : '未配置' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="端口池" min-width="200">
          <template #default="{ row }">
            <div class="cell-main mono">{{ row.remotePortStart }} ~ {{ row.remotePortEnd }}</div>
            <div class="cell-sub">容量 {{ row.portCapacity }} 个，每台 HA 占一个</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="serverStatusOf(row.status).type" effect="light" round>
              {{ serverStatusOf(row.status).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEnable(row)" v-hasPermi="['saas:iot:frp:enable']">
              启用隧道
            </el-button>
            <el-button link type="primary" @click="openPortUsage(row)" v-hasPermi="['saas:iot:frp:query']">
              端口详情
            </el-button>
            <el-button link type="primary" @click="openForm(row.id)" v-hasPermi="['saas:iot:frp:update']">
              编辑
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['saas:iot:frp:delete']">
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

    <!-- 隧道列表 -->
    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          隧道明细 <b>{{ overview.tunnels?.length || 0 }}</b> 条
          <span class="sub-hint">「在线」只代表服务端能访问到 HA，不代表设备可控</span>
        </div>
        <el-button :loading="overviewLoading" @click="getOverviewData">
          <Icon icon="ep:refresh" class="mr-5px" /> 刷新总览
        </el-button>
      </div>

      <el-table v-loading="overviewLoading" :data="overview.tunnels || []" row-key="instanceId">
        <el-table-column label="HA 实例" min-width="180">
          <template #default="{ row }">
            <div class="cell-main">{{ row.instanceName }}</div>
            <div class="cell-sub">{{ row.serverName || '服务端已删除' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="映射地址" min-width="260">
          <template #default="{ row }">
            <el-link
              v-if="row.accessUrl"
              type="primary"
              :href="row.accessUrl"
              target="_blank"
              :underline="false"
              class="mono"
            >
              {{ row.accessUrl }}
            </el-link>
            <span v-else class="cell-sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="远程端口" width="110" align="center">
          <template #default="{ row }">
            <span class="mono">{{ row.remotePort || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="130" align="center">
          <template #default="{ row }">
            <el-tooltip :disabled="!row.message" :content="row.message || ''" placement="top" :show-after="200">
              <el-tag :type="tunnelStatusOf(row.status).type" effect="light" round>
                {{ tunnelStatusOf(row.status).label }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="最近在线" width="170" align="center">
          <template #default="{ row }">
            <span class="cell-sub">
              {{ row.lastSeen ? formatDate(row.lastSeen, 'YYYY-MM-DD HH:mm') : '从未成功' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :loading="refreshingId === row.instanceId"
              @click="handleRefresh(row)"
              v-hasPermi="['saas:iot:frp:refresh']"
            >
              刷新状态
            </el-button>
            <el-button link type="primary" @click="openConfig(row)" v-hasPermi="['saas:iot:frp:config']">
              查看配置
            </el-button>
            <el-button link type="danger" @click="handleDisable(row)" v-hasPermi="['saas:iot:frp:disable']">
              停用
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </ContentWrap>

    <!-- 新增 / 编辑服务端 -->
    <FrpServerForm ref="serverFormRef" @success="refreshAll" />

    <!-- 客户端配置 -->
    <FrpConfigDialog ref="configDialogRef" />

    <!-- 端口详情 -->
    <el-dialog v-model="portVisible" title="端口池使用情况" width="620px" append-to-body>
      <div v-loading="portLoading">
        <template v-if="portUsage">
          <div class="usage-row">
            <span class="usage-name">{{ portUsage.serverName }}</span>
            <span class="cell-sub mono">{{ portUsage.portStart }} ~ {{ portUsage.portEnd }}</span>
          </div>
          <el-progress
            :percentage="portUsage.usageRate"
            :status="portUsage.usageRate >= 90 ? 'exception' : undefined"
            :stroke-width="14"
          />
          <div class="usage-meta">
            已用 <b>{{ portUsage.usedCount }}</b> / 共 {{ portUsage.totalCount }}，剩余
            {{ portUsage.availableCount }} 个
          </div>
          <div class="used-title">已占用端口</div>
          <div v-if="portUsage.usedPorts?.length" class="used-tags">
            <el-tag v-for="port in portUsage.usedPorts" :key="port" type="info" class="used-tag">
              {{ port }}
            </el-tag>
          </div>
          <el-empty v-else description="还没有实例占用端口" :image-size="60" />
        </template>
      </div>
      <template #footer>
        <el-button type="primary" @click="portVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 启用隧道 -->
    <el-dialog v-model="enableVisible" title="启用隧道" width="560px" append-to-body>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        class="mb-12px"
        title="服务端会自动分配一个空闲端口，并把访问地址回填到实例上"
        description="前提：这个 HA 实例已经挂到项目上（否则映射出来的地址没人能定位到是哪个店）。启用后把生成的配置交给现场装 frpc。"
      />
      <el-form label-width="96px">
        <el-form-item label="服务端">
          <span class="mono">{{ enableServer?.name }}</span>
          <span class="cell-sub ml-8px">{{ enableServer?.serverAddr }}:{{ enableServer?.serverPort }}</span>
        </el-form-item>
        <el-form-item label="HA 实例">
          <el-select
            v-model="enableInstanceId"
            filterable
            placeholder="选择要接隧道的 HA 实例"
            class="!w-full"
          >
            <el-option
              v-for="item in instanceOptions"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            >
              <span>{{ item.name }}</span>
              <span class="option-sub">{{ item.location || item.baseUrl }}</span>
            </el-option>
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="enableVisible = false">取消</el-button>
        <el-button type="primary" :loading="enableLoading" :disabled="!enableInstanceId" @click="submitEnable">
          分配端口并生成配置
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import FrpServerForm from './FrpServerForm.vue'
import FrpConfigDialog from './FrpConfigDialog.vue'
import {
  FRP_SERVER_STATUS,
  FRP_STATUS,
  getFrpServerPage,
  deleteFrpServer,
  getPortUsage,
  getFrpOverview,
  enableFrp,
  disableFrp,
  refreshFrpStatus,
  type FrpServerVO,
  type FrpPortUsageVO,
  type FrpOverviewVO,
  type FrpTunnelVO
} from '@/api/saas/iot/frp'
import { getInstanceSimpleList, type HaInstanceVO } from '@/api/saas/iot/instance'

defineOptions({ name: 'SaasIotFrp' })

useTitle('frp 组网')

const message = useMessage()

const loading = ref(true)
const overviewLoading = ref(false)
const refreshingId = ref<number | undefined>(undefined)
const list = ref<FrpServerVO[]>([])
const total = ref(0)
const queryFormRef = ref()

const overview = ref<FrpOverviewVO>({
  totalCount: 0,
  onlineCount: 0,
  disconnectedCount: 0,
  notConfiguredCount: 0,
  clientNotStartedCount: 0,
  tunnels: []
})

const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  name: undefined as string | undefined,
  status: undefined as number | undefined
})

const serverStatusOf = (status?: number) =>
  FRP_SERVER_STATUS[(status ?? 1) as keyof typeof FRP_SERVER_STATUS] || FRP_SERVER_STATUS[0]

const tunnelStatusOf = (status?: number) =>
  FRP_STATUS[(status ?? 0) as keyof typeof FRP_STATUS] || FRP_STATUS[0]

const getList = async () => {
  loading.value = true
  try {
    const data = await getFrpServerPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const getOverviewData = async () => {
  overviewLoading.value = true
  try {
    overview.value = await getFrpOverview()
  } finally {
    overviewLoading.value = false
  }
}

const refreshAll = async () => {
  await Promise.all([getList(), getOverviewData()])
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.name = undefined
  queryParams.status = undefined
  handleQuery()
}

// ============ 服务端 ============

const serverFormRef = ref<InstanceType<typeof FrpServerForm>>()
const configDialogRef = ref<InstanceType<typeof FrpConfigDialog>>()

const openForm = (id?: number) => {
  serverFormRef.value?.open(id)
}

const handleDelete = async (row: FrpServerVO) => {
  await message.delConfirm(
    `确定删除服务端「${row.name}」吗？上面还有实例在跑隧道时不允许删除，请先停用那些隧道`
  )
  await deleteFrpServer(row.id!)
  message.success('删除成功')
  await refreshAll()
}

// ============ 端口详情 ============

const portVisible = ref(false)
const portLoading = ref(false)
const portUsage = ref<FrpPortUsageVO | null>(null)

const openPortUsage = async (row: FrpServerVO) => {
  portVisible.value = true
  portUsage.value = null
  portLoading.value = true
  try {
    portUsage.value = await getPortUsage(row.id!)
  } finally {
    portLoading.value = false
  }
}

// ============ 启用隧道 ============

const enableVisible = ref(false)
const enableLoading = ref(false)
const enableServer = ref<FrpServerVO | null>(null)
const enableInstanceId = ref<number | undefined>(undefined)
const instanceOptions = ref<HaInstanceVO[]>([])

const openEnable = async (row: FrpServerVO) => {
  enableVisible.value = true
  enableServer.value = row
  enableInstanceId.value = undefined
  if (instanceOptions.value.length === 0) {
    // 实例下拉直接用实例模块的接口：这里只读，不碰那边任何逻辑
    instanceOptions.value = await getInstanceSimpleList()
  }
}

const submitEnable = async () => {
  if (!enableInstanceId.value || !enableServer.value?.id) return
  enableLoading.value = true
  try {
    const config = await enableFrp(enableInstanceId.value, enableServer.value.id)
    enableVisible.value = false
    message.success(`端口 ${config.remotePort} 已分配，访问地址 ${config.accessUrl}`)
    await refreshAll()
    const instance = instanceOptions.value.find((item) => item.id === enableInstanceId.value)
    // 直接把刚生成的配置铺到弹窗里，不让用户再点一次
    configDialogRef.value?.open(enableInstanceId.value, instance?.name, config)
  } finally {
    enableLoading.value = false
  }
}

// ============ 隧道操作 ============

const openConfig = (row: FrpTunnelVO) => {
  configDialogRef.value?.open(row.instanceId, row.instanceName)
}

const handleRefresh = async (row: FrpTunnelVO) => {
  refreshingId.value = row.instanceId
  try {
    const result = await refreshFrpStatus(row.instanceId)
    // 探活失败是业务结果（客户端没起 / 端口没放行），用 error 提示而不是当接口异常
    if (result.status === 2) {
      message.success(result.message || '隧道在线')
    } else {
      message.error(result.message || '隧道不通')
    }
    await getOverviewData()
  } finally {
    refreshingId.value = undefined
  }
}

const handleDisable = async (row: FrpTunnelVO) => {
  await message.delConfirm(
    `确定停用「${row.instanceName}」的隧道吗？端口会被回收，现场 frpc 立刻断开，访问地址退回内网地址`
  )
  await disableFrp(row.instanceId)
  message.success('已停用')
  await refreshAll()
}

onMounted(refreshAll)
</script>

<style lang="scss" scoped>
.frp-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.stat-card {
  padding: 16px 16px;
  border-radius: 8px;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));

  &__label {
    font-size: 13px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  &__value {
    margin-top: 8px;
    font-size: 26px;
    font-weight: 600;
    line-height: 1.2;
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }

  &__hint {
    margin-top: 4px;
    font-size: 12px;
    color: var(--text-secondary);
  }

  &--ok &__value {
    color: var(--el-color-success, var(--color-palette-67c23a));
  }

  &--bad &__value {
    color: var(--el-color-danger, var(--color-palette-f56c6c));
  }

  &--warn &__value {
    color: var(--el-color-warning, var(--color-palette-e6a23c));
  }
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.left-hint {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.sub-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary);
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
  font-family: Menlo, Consolas, monospace;
}

.option-sub {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.usage-row {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 8px;
}

.usage-name {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.usage-meta {
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
  }
}

.used-title {
  margin: 16px 0 8px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.used-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  max-height: 160px;
  overflow: auto;
}

.used-tag {
  font-family: Menlo, Consolas, monospace;
}

.ml-8px {
  margin-left: 8px;
}
</style>
