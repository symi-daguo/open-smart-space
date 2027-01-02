<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="agent-key-page">
      <el-alert
        class="tip"
        type="warning"
        :closable="false"
        show-icon
        title="明文 Key 只在创建时显示一次"
        description="库里只保存 SHA-256 摘要和前 16 位前缀，任何接口都取不回明文。丢了就只能重新生成一把。"
      />

      <!--
        Agent 的权限完全继承「归属账号」的角色，没有机器人维度的独立开关。
        挂到租户管理员 / 超管，机器人就能读成本价、全部门店数据这些敏感字段，
        而审计日志里只会显示「某用户查了产品详情」，事后追责看不出是机器人拿的。
        所以这里只做提示、不做强制校验：高权限 Agent 是合法场景，硬拦会挡住它。
      -->
      <el-alert
        class="tip"
        type="info"
        :closable="false"
        show-icon
        title="机器人账号请使用普通角色"
        description="Key 的权限完全继承归属账号的角色。挂管理员角色（租户管理员 / 超管），机器人会同时获得成本价、全部门店数据等敏感权限，事后审计只能看到「某用户查过」，分不清是人还是机器人。"
      />

    <ContentWrap>
      <div class="mcp-card">
        <div class="mcp-info">
          <div class="mcp-title">
            MCP 接入
            <el-tag size="small" type="success" effect="plain">Claude Desktop / Cursor 可用</el-tag>
          </div>
          <p class="mcp-desc">
            外部 Agent 用下面这个地址，按 Model Context Protocol 标准协议发现并调用工具
            （服务端自动协商协议版本，兼容最新无状态协议与旧版 initialize）。
            可见工具 = 下方为机器人勾选的工具
            ∩ 所属板块已启用。鉴权用 <code>X-Api-Key</code> 或 <code>Authorization: Bearer</code>，
            写操作仍受「需确认」与金额阈值限制。
          </p>
          <div class="mcp-endpoint">
            <el-input :model-value="mcpEndpoint" readonly size="small" />
            <el-button size="small" @click="copyMcpEndpoint">复制地址</el-button>
            <el-button size="small" @click="copyMcpConfig">复制客户端配置</el-button>
          </div>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="88px">
        <el-form-item label="机器人账号">
          <el-select
            v-model="queryParams.robotUserId"
            placeholder="全部账号"
            clearable
            filterable
            class="!w-220px"
          >
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :label="userLabel(u)"
              :value="u.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option v-for="(v, k) in KEY_STATUS" :key="k" :label="v.label" :value="Number(k)" />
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
        <span class="sub-hint">
          一行 = 一把 key。停用或删除后，持有这把 key 的 Agent 会立刻调用失败。
        </span>
        <div class="toolbar-actions">
          <el-button
            plain
            @click="accessVisible = true"
            v-hasPermi="['saas:agent:tool:query']"
          >
            <Icon icon="ep:view" class="mr-5px" /> 授权总览
          </el-button>
          <el-button type="primary" @click="openCreate" v-hasPermi="['saas:agent:key:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 生成 Key
          </el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="备注名" min-width="180">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name || '未命名' }}</div>
            <div class="cell-sub">创建于 {{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Key 前缀" width="180">
          <template #default="{ row }">
            <span class="mono">{{ row.keyPrefix }}</span>
          </template>
        </el-table-column>
        <el-table-column label="归属账号" min-width="190" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ userName(row.robotUserId) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="statusOf(row.status).type" effect="light" round>
              {{ statusOf(row.status).label }}
            </el-tag>
            <el-tag v-if="row.expired" type="danger" size="small" effect="plain" class="ml-6px">
              已过期
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="到期时间" width="170" align="center">
          <template #default="{ row }">
            <span v-if="row.expiresAt" :class="row.expired ? 'expired-text' : 'tabular-nums'">
              {{ formatDate(row.expiresAt, 'YYYY-MM-DD HH:mm') }}
            </span>
            <span v-else class="muted">长期有效</span>
          </template>
        </el-table-column>
        <el-table-column label="最后使用" width="170" align="center">
          <template #default="{ row }">
            <span v-if="row.lastUsedAt" class="tabular-nums">
              {{ formatDate(row.lastUsedAt, 'YYYY-MM-DD HH:mm') }}
            </span>
            <span v-else class="muted">从未使用</span>
          </template>
        </el-table-column>
        <el-table-column label="限流 / IP" min-width="180">
          <template #default="{ row }">
            <div class="cell-sub">{{ row.rateLimit || 600 }} 次/分钟</div>
            <div class="cell-sub">{{ row.ipWhitelist || '不限 IP' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openSettings(row)">工具与策略</el-button>
            <el-button
              link
              :type="row.status === 0 ? 'warning' : 'success'"
              @click="handleToggleStatus(row)"
              v-hasPermi="['saas:agent:key:update']"
            >
              {{ row.status === 0 ? '停用' : '启用' }}
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:agent:key:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
<TableEmptyState>
          <el-empty description="还没有 API Key，点右上角「生成 Key」开始接入 Agent" />
        </TableEmptyState>
</template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- ============ 生成 Key ============ -->
    <el-dialog v-model="createVisible" title="生成 API Key" width="560px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="机器人账号" prop="robotUserId">
          <el-select v-model="form.robotUserId" placeholder="选择归属账号" filterable class="!w-full">
            <el-option
              v-for="u in userOptions"
              :key="u.id"
              :label="userLabel(u)"
              :value="u.id"
            />
          </el-select>
          <!-- 选账号的那一刻是唯一能阻止「给机器人挂管理员」的时机，提示放这里最有用 -->
          <div class="form-hint-block">建议选普通角色的账号。挂管理员角色会让这把 Key 同时拥有成本价、全部门店数据等权限。</div>
        </el-form-item>
        <el-form-item label="备注名">
          <el-input v-model="form.name" maxlength="64" placeholder="如：门店助手-演示" />
        </el-form-item>
        <el-form-item label="到期时间">
          <el-date-picker
            v-model="form.expiresAt"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="不填表示长期有效"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="IP 白名单">
          <el-input
            v-model="form.ipWhitelist"
            maxlength="255"
            placeholder="如 203.0.113.0/24,198.51.100.7；不填表示不限"
          />
        </el-form-item>
        <el-form-item label="限流">
          <el-input-number v-model="form.rateLimit" :min="1" :max="60000" :step="60" />
          <span class="form-hint">次/分钟</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreate">生成</el-button>
      </template>
    </el-dialog>

    <!-- ============ 明文只显示一次 ============ -->
    <el-dialog v-model="plainVisible" title="Key 已生成" width="620px" append-to-body>
      <el-alert
        type="error"
        :closable="false"
        show-icon
        title="请立刻复制，关闭这个弹窗后无法再次查看"
        description="服务端只保存了摘要，没有明文可以找回。"
      />
      <div class="plain-box">
        <code class="plain-key">{{ plainKey }}</code>
        <el-button type="primary" plain @click="copyPlain">{{ copied ? '已复制' : '复制' }}</el-button>
      </div>
      <div class="plain-meta">
        <span>备注：{{ plainName || '未命名' }}</span>
        <span>前缀：{{ plainPrefix }}</span>
      </div>
      <template #footer>
        <el-button type="primary" @click="plainVisible = false">我已保存</el-button>
      </template>
    </el-dialog>

    <!-- ============ 工具与策略 ============ -->
    <el-drawer v-model="settingsVisible" :title="settingsTitle" size="640px" append-to-body>
      <div v-loading="settingsLoading" class="settings-body">
        <el-alert
          v-if="!settingsRobotId"
          type="info"
          :closable="false"
          show-icon
          title="这行没有归属账号，无法配置工具与策略"
        />
        <template v-else>
          <h4 class="section-title">工具白名单</h4>
          <p class="sub-hint">保存时提交的就是全量：没勾上的工具会被收回。</p>
          <!--
            这句话必须写出来：站内助手读的是 agent_llm_config.allowed_tools，
            根本不查 agent_tool 表。不说明清楚，管理员在后台关掉「登记收支」后
            会以为助手也记不了账，实际照样能记 —— 授权面板给了虚假的安全感，
            比没有面板更危险。
          -->
          <el-alert
            type="warning"
            :closable="false"
            show-icon
            class="mb-3"
            title="此授权仅对通过 API Key 调用的外部机器人生效"
            description="站内「经营助手」与「知识问答」不受这里控制。要限制助手可用的工具，请在「Agent 授权 → 大模型配置」里设置工具白名单（留空表示不限制）。"
          />
          <el-table :data="toolRows" size="small">
            <el-table-column label="工具" min-width="200">
              <template #default="{ row }">
                <div class="cell-main">{{ row.label || row.toolName }}</div>
                <div class="cell-sub">{{ row.toolName }}</div>
              </template>
            </el-table-column>
            <el-table-column label="板块" width="110">
              <template #default="{ row }">
                <el-tag v-if="row.moduleName" size="small" effect="plain" :type="row.moduleEnabled === false ? 'info' : ''">
                  {{ row.moduleName }}
                </el-tag>
                <span v-else class="cell-sub">—</span>
                <el-tooltip v-if="row.moduleEnabled === false" content="板块已关闭：该工具不会暴露给模型，也无法被外部 Agent 调用">
                  <el-tag size="small" type="warning" effect="plain" class="ml-4px">已关闭</el-tag>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="风险" width="80" align="center">
              <template #default="{ row }">
                <el-tag :type="riskOf(row.riskLevel).type" size="small" effect="plain">
                  {{ riskOf(row.riskLevel).label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="允许" width="70" align="center">
              <template #default="{ row }">
                <el-switch v-model="row.enabled" :disabled="row.moduleEnabled === false" />
              </template>
            </el-table-column>
            <el-table-column label="需确认" width="80" align="center">
              <template #default="{ row }">
                <el-switch v-model="row.needConfirm" />
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <div class="row-actions">
            <el-button
              type="primary"
              size="small"
              :loading="toolSaving"
              @click="handleSaveTools"
              v-hasPermi="['saas:agent:tool:save']"
            >
              保存工具
            </el-button>
          </div>

          <h4 class="section-title">调用策略</h4>
          <el-form :model="policy" label-width="110px" class="policy-form">
            <el-form-item label="时间窗">
              <el-input v-model="policy.timeWindow" placeholder="如 09:00-18:00；不填表示不限" />
            </el-form-item>
            <el-form-item label="单批最大条数">
              <el-input-number v-model="policy.maxBatchSize" :min="1" :max="1000" />
            </el-form-item>
            <el-form-item label="每日配额">
              <el-input-number v-model="policy.dailyQuota" :min="1" :max="1000000" :step="500" />
            </el-form-item>
            <el-form-item label="状态">
              <el-radio-group v-model="policy.status">
                <el-radio :value="0">启用</el-radio>
                <el-radio :value="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item>
              <el-button
                type="primary"
                size="small"
                :loading="policySaving"
                @click="handleSavePolicy"
                v-hasPermi="['saas:agent:policy:save']"
              >
                保存策略
              </el-button>
              <span class="form-hint">本轮只存不执行，限流与配额由未来的网关执法</span>
            </el-form-item>
          </el-form>
        </template>
      </div>
    </el-drawer>

    <!-- 工具授权总览：站内助手白名单 / API Key 授权 / 板块开关三层合并只读视图 -->
    <AccessOverviewDialog v-model:visible="accessVisible" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive, onMounted } from 'vue'
import { useClipboard } from '@vueuse/core'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getSimpleUserList } from '@/api/system/user'
import {
  KEY_STATUS,
  RISK_LEVEL,
  getKeyPage,
  createKey,
  updateKeyStatus,
  deleteKey,
  getToolCatalog,
  getToolList,
  saveTools,
  getPolicy,
  savePolicy,
  type AgentKeyVO,
  type AgentToolVO,
  type AgentPolicyVO
} from '@/api/saas/agent'
import AccessOverviewDialog from './AccessOverviewDialog.vue'

defineOptions({ name: 'SaasAgentKey' })

useTitle('API Key')

const message = useMessage()
const { copy, copied } = useClipboard({ legacy: true })

// 工具授权总览弹窗
const accessVisible = ref(false)

/** MCP 端点：当前站点 + API 前缀，部署到反代后也能复制出可直接用的地址 */
const mcpEndpoint = computed(() => {
  const base = import.meta.env.VITE_API_URL || '/admin-api'
  return `${window.location.origin}${base}/saas/agent/mcp`
})

const copyMcpEndpoint = async () => {
  await copy(mcpEndpoint.value)
  message.success('MCP 地址已复制')
}

const copyMcpConfig = async () => {
  const config = JSON.stringify(
    {
      mcpServers: {
        'open-smart-space': {
          type: 'http',
          url: mcpEndpoint.value,
          headers: { 'X-Api-Key': 'sk-在此填入创建 Key 时保存的明文' }
        }
      }
    },
    null,
    2
  )
  await copy(config)
  message.success('客户端配置已复制；请把 sk- 占位替换成真实 Key')
}

const loading = ref(true)
const list = ref<AgentKeyVO[]>([])
const total = ref(0)
const userOptions = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  robotUserId: undefined as number | undefined,
  status: undefined as number | undefined
})

/**
 * 账号显示名
 *
 * 数据源是 /system/user/list-all-simple，它只返回 id / nickname / deptName，
 * **没有 username**。之前无条件拼 `（${u.username}）`，页面上直接显示
 * 「平台管理员（undefined）」——看起来像系统坏了。
 * 改成用 deptName（有值，且比用户名更能区分同名的人）。
 */
const userLabel = (u: any) => {
  if (!u) return '—'
  const name = u.nickname || `账号 #${u.id}`
  return u.deptName ? `${name}（${u.deptName}）` : name
}
const userName = (id?: number) => {
  const u = userOptions.value.find((item) => item.id === id)
  return u ? userLabel(u) : id ? `账号 #${id}` : '—'
}
const statusOf = (status?: number) =>
  KEY_STATUS[(status ?? 0) as keyof typeof KEY_STATUS] || KEY_STATUS[0]
const riskOf = (level?: string) =>
  RISK_LEVEL[(level || 'high') as keyof typeof RISK_LEVEL] || RISK_LEVEL.high

// ============ 列表 ============

const getList = async () => {
  loading.value = true
  try {
    const params: Record<string, any> = {
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize
    }
    if (queryParams.robotUserId) params.robotUserId = queryParams.robotUserId
    if (queryParams.status !== undefined && queryParams.status !== null) {
      params.status = queryParams.status
    }
    const data = await getKeyPage(params)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.robotUserId = undefined
  queryParams.status = undefined
  handleQuery()
}

// ============ 生成 ============

const createVisible = ref(false)
const submitting = ref(false)
const formRef = ref()
const form = reactive({
  robotUserId: undefined as number | undefined,
  name: '',
  expiresAt: undefined as string | undefined,
  ipWhitelist: '',
  rateLimit: 600
})

const rules = {
  robotUserId: [{ required: true, message: '请选择归属账号', trigger: 'change' }]
}

const openCreate = () => {
  form.robotUserId = queryParams.robotUserId
  form.name = ''
  form.expiresAt = undefined
  form.ipWhitelist = ''
  form.rateLimit = 600
  createVisible.value = true
}

const plainVisible = ref(false)
const plainKey = ref('')
const plainPrefix = ref('')
const plainName = ref('')

const handleCreate = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    const res = await createKey({
      robotUserId: form.robotUserId as number,
      name: form.name || undefined,
      expiresAt: form.expiresAt,
      ipWhitelist: form.ipWhitelist || undefined,
      rateLimit: form.rateLimit
    })
    createVisible.value = false
    plainKey.value = res.plainKey
    plainPrefix.value = res.keyPrefix
    plainName.value = res.name || ''
    plainVisible.value = true
    getList()
  } finally {
    submitting.value = false
  }
}

const copyPlain = async () => {
  await copy(plainKey.value)
  message.success('已复制到剪贴板')
}

// ============ 启停 / 删除 ============

const handleToggleStatus = async (row: AgentKeyVO) => {
  const next = row.status === 0 ? 1 : 0
  if (next === 1) {
    await message.confirm(
      `停用后「${row.name || row.keyPrefix}」会立刻无法调用，确定停用吗？`,
      '停用 API Key'
    )
  }
  await updateKeyStatus(row.id!, next)
  message.success(next === 1 ? '已停用' : '已启用')
  getList()
}

const handleDelete = async (row: AgentKeyVO) => {
  await message.delConfirm(
    `删除后这把 key 立即失效且无法恢复（审计日志会保留）。确定删除「${
      row.name || row.keyPrefix
    }」吗？`
  )
  await deleteKey(row.id!)
  message.success('已删除')
  getList()
}

// ============ 工具与策略 ============

const settingsVisible = ref(false)
const settingsLoading = ref(false)
const settingsRobotId = ref<number>()
const settingsTitle = ref('工具与策略')
const toolRows = ref<AgentToolVO[]>([])
const toolSaving = ref(false)
const policySaving = ref(false)
const policy = reactive<AgentPolicyVO>({
  timeWindow: '',
  maxBatchSize: 100,
  dailyQuota: 10000,
  status: 0
})

const openSettings = async (row: AgentKeyVO) => {
  settingsVisible.value = true
  settingsRobotId.value = row.robotUserId
  settingsTitle.value = `工具与策略 — ${row.name || row.keyPrefix}`
  if (!row.robotUserId) return

  settingsLoading.value = true
  try {
    // 目录是「能配什么」，已存的行是「现在配成什么样」，两边按 toolName 合并
    const [catalog, saved, savedPolicy] = await Promise.all([
      getToolCatalog(),
      getToolList(row.robotUserId),
      getPolicy(row.robotUserId)
    ])
    const savedMap = new Map((saved || []).map((item) => [item.toolName, item]))
    toolRows.value = (catalog || []).map((item) => {
      const hit = savedMap.get(item.toolName)
      return {
        toolName: item.toolName,
        label: item.label,
        riskLevel: item.riskLevel,
        description: item.description,
        // 没配过的工具默认关：白名单应该从「都不许」开始
        enabled: hit ? !!hit.enabled : false,
        needConfirm: hit ? !!hit.needConfirm : !!item.needConfirm,
        module: item.module,
        moduleName: item.moduleName,
        moduleEnabled: item.moduleEnabled
      }
    })
    policy.timeWindow = savedPolicy?.timeWindow || ''
    policy.maxBatchSize = savedPolicy?.maxBatchSize ?? 100
    policy.dailyQuota = savedPolicy?.dailyQuota ?? 10000
    policy.status = savedPolicy?.status ?? 0
  } finally {
    settingsLoading.value = false
  }
}

const handleSaveTools = async () => {
  if (!settingsRobotId.value) return
  toolSaving.value = true
  try {
    await saveTools({
      robotUserId: settingsRobotId.value,
      tools: toolRows.value.map((row) => ({
        toolName: row.toolName,
        enabled: !!row.enabled,
        needConfirm: !!row.needConfirm
      }))
    })
    message.success('工具白名单已保存')
  } finally {
    toolSaving.value = false
  }
}

const handleSavePolicy = async () => {
  if (!settingsRobotId.value) return
  policySaving.value = true
  try {
    await savePolicy({
      robotUserId: settingsRobotId.value,
      timeWindow: policy.timeWindow || undefined,
      maxBatchSize: policy.maxBatchSize,
      dailyQuota: policy.dailyQuota,
      status: policy.status
    })
    message.success('调用策略已保存')
  } finally {
    policySaving.value = false
  }
}

onMounted(async () => {
  // 账号下拉只是辅助展示与筛选，失败不该挡住列表
  userOptions.value = (await getSimpleUserList().catch(() => [])) || []
  await getList()
})
</script>

<style lang="scss" scoped>
.agent-key-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.tip {
  border-radius: 8px;

  & + .tip {
    margin-top: 8px;
  }
}

.form-hint-block {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.mcp-card {
  display: flex;
  gap: 16px;
}

.mcp-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.mcp-desc {
  margin: 8px 0 12px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
}

.mcp-desc code {
  padding: 1px 4px;
  border-radius: 3px;
  background: var(--el-fill-color-light);
  font-family: var(--el-font-family-mono, monospace);
}

.mcp-endpoint {
  display: flex;
  gap: 8px;
  max-width: 760px;
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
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

.tabular-nums {
  font-variant-numeric: tabular-nums;
}

.expired-text {
  color: var(--danger-text);
  font-variant-numeric: tabular-nums;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
}

.ml-6px {
  margin-left: 8px;
}

.plain-box {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 16px 0 8px;
  padding: 12px;
  background: var(--el-fill-color-light, var(--color-palette-f5f7fa));
  border-radius: 8px;
}

.plain-key {
  flex: 1;
  word-break: break-all;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 13px;
}

.plain-meta {
  display: flex;
  gap: 24px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.settings-body {
  min-height: 200px;
}

.section-title {
  margin: 8px 0 4px;
  font-size: 14px;
  font-weight: 600;
}

.row-actions {
  margin: 12px 0 16px;
}

.policy-form {
  margin-top: 8px;
}

.form-hint {
  margin-left: 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

/* el-alert 的 warning 说明文字在亮色下是浅橙（var(--color-palette-e6a23c)），白底对比度仅 1.87。
   标题保留 warning 图标与底色（语义不丢），说明文字加深到常规色。
   用 .el-alert 前缀提升特异性，否则会被 el-alert 自身的内联变量盖掉。 */
:deep(.el-alert .el-alert__description) {
  color: var(--el-text-color-regular) !important;
}
</style>