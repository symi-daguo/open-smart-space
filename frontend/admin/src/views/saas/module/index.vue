<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as ModuleApi from '@/api/saas/module'
import type { LinkageRuleVO, ModuleVO } from '@/api/saas/module'
import { getTypeList } from '@/api/saas/aftersale'
import { invalidateModuleCache } from '@/utils/moduleFilter'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SaasModule' })

/**
 * 板块管理：一个开关同时管三件事
 *   1. 左侧菜单是否露出（前端按同一份状态过滤路由）
 *   2. 接口是否可用（后端 ModuleSwitchFilter 返回 404）
 *   3. Agent 工具是否下架（按板块登记的工具前缀过滤）
 *
 * 状态按租户隔离，落表 saas_module_setting；没配置过的板块走注册表默认值，
 * 所以升级不会把客户已有的开关冲掉。
 */

const loading = ref(false)
const saving = ref('')
const resetting = ref(false)
const rows = ref<ModuleVO[]>([])

const enabledCount = computed(() => rows.value.filter((r) => r.enabled).length)
const disabledCount = computed(() => rows.value.filter((r) => !r.enabled).length)
const coreCount = computed(() => rows.value.filter((r) => r.core).length)
const dirtyCount = computed(
  () => rows.value.filter((r) => !r.core && r.enabled !== r.defaultEnabled).length
)

async function load() {
  loading.value = true
  try {
    rows.value = (await ModuleApi.getModuleList()) || []
  } catch (e) {
    ElMessage.error(`读取板块失败：${(e as Error).message || '请查看控制台'}`)
  } finally {
    loading.value = false
  }
}

/** 关闭前提示「谁在用」：被依赖的板块一关，依赖方的关联数据会一起不可用 */
async function toggle(row: ModuleVO) {
  if (row.core) {
    ElMessage.warning(`「${row.name}」是核心板块，不能关闭`)
    return
  }
  const next = !row.enabled
  if (!next && row.blockedBy?.length) {
    try {
      await ElMessageBox.confirm(
        `「${row.name}」正被 ${row.blockedBy.join('、')} 使用。关闭后这些板块里与它相关的数据将无法读取，确定继续？`,
        '有关联板块正在使用',
        { type: 'warning', confirmButtonText: '仍然关闭', cancelButtonText: '取消' }
      )
    } catch {
      return
    }
  }
  saving.value = row.code
  try {
    await ModuleApi.updateModule({ code: row.code, enabled: next, sort: row.sort })
    row.enabled = next
    invalidateModuleCache()
    ElMessage.success(`「${row.name}」已${next ? '启用' : '关闭'}，刷新页面后菜单生效`)
    await load()
  } catch (e) {
    ElMessage.error(`操作失败：${(e as Error).message || '请查看控制台'}`)
  } finally {
    saving.value = ''
  }
}

/** 上下移动：与相邻板块交换 sort，只影响这一个板块的位置 */
async function move(row: ModuleVO, dir: -1 | 1) {
  const list = rows.value
  const idx = list.findIndex((r) => r.code === row.code)
  const target = list[idx + dir]
  if (idx < 0 || !target) {
    ElMessage.warning(dir < 0 ? '已经是第一个了' : '已经是最后一个了')
    return
  }
  saving.value = row.code
  try {
    const aSort = row.sort
    const bSort = target.sort
    // 历史数据可能两条 sort 相同：相同就只把当前这条挪到相邻位，避免「交换等于没动」
    const nextASort = aSort === bSort ? bSort + dir : bSort
    const nextBSort = aSort === bSort ? bSort : aSort
    await ModuleApi.updateModule({ code: row.code, enabled: row.enabled, sort: nextASort })
    await ModuleApi.updateModule({ code: target.code, enabled: target.enabled, sort: nextBSort })
    invalidateModuleCache()
    ElMessage.success(`「${row.name}」已${dir < 0 ? '上移' : '下移'}`)
    await load()
  } catch (e) {
    ElMessage.error(`调整失败：${(e as Error).message || '请查看控制台'}`)
  } finally {
    saving.value = ''
  }
}

async function reset() {
  try {
    await ElMessageBox.confirm(
      '将把当前租户的所有板块开关恢复为默认值（不删除任何业务数据），确定继续？',
      '恢复默认',
      { type: 'warning', confirmButtonText: '恢复', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  resetting.value = true
  try {
    await ModuleApi.resetModules()
    invalidateModuleCache()
    await load()
    ElMessage.success('已恢复默认开关，刷新页面后菜单生效')
  } catch (e) {
    ElMessage.error(`恢复失败：${(e as Error).message || '请查看控制台'}`)
  } finally {
    resetting.value = false
  }
}

// ==================== 板块联动 ====================

const linkageLoading = ref(false)
const savingLinkage = ref('')
const linkageRows = ref<LinkageRuleVO[]>([])
const typeOptions = ref<any[]>([])

async function loadLinkage() {
  linkageLoading.value = true
  try {
    // 下拉 option 的 value 统一为字符串；小整数 id 后端仍按 number 序列化，
    // 不转字符串会导致 v-model 匹配不到 label，页面直接回显原始数字（如 107151）
    linkageRows.value = ((await ModuleApi.getLinkageRuleList()) || []).map((r: any) => ({
      ...r,
      typeId: r.typeId == null || r.typeId === '' ? r.typeId : String(r.typeId)
    }))
  } catch (e) {
    ElMessage.error(`读取联动规则失败：${(e as Error).message || '请查看控制台'}`)
  } finally {
    linkageLoading.value = false
  }
}

async function loadTypes() {
  // 售后类型是联动的建单参数；没有售后权限的账号读不到也不该报错，只是下拉为空
  typeOptions.value = (await getTypeList().catch(() => [])) || []
}

/** 雪花 id 是 19 位，超过 JS 安全整数，提交前统一转字符串，不能 Number()/隐式转数字 */
function normalizeTypeId(row: LinkageRuleVO): string | undefined {
  return row.typeId == null || row.typeId === '' ? undefined : String(row.typeId)
}

/** 切换开关：开启前必须已有售后类型 */
async function toggleLinkage(row: LinkageRuleVO) {
  const next = !row.enabled
  if (next && !row.typeId) {
    ElMessage.warning('请先在「自动建单类型」里选择售后类型，再开启联动')
    return
  }
  savingLinkage.value = row.code
  try {
    await ModuleApi.updateLinkageRule({ code: row.code, enabled: next, typeId: normalizeTypeId(row) })
    ElMessage.success(`「${row.name}」已${next ? '开启' : '关闭'}`)
    await loadLinkage()
  } catch (e) {
    ElMessage.error(`操作失败：${(e as Error).message || '请查看控制台'}`)
    await loadLinkage()
  } finally {
    savingLinkage.value = ''
  }
}

/** 改自动建单类型：立即保存（关闭状态下也保存，下次开启不用重选） */
async function changeLinkageType(row: LinkageRuleVO) {
  savingLinkage.value = row.code
  try {
    await ModuleApi.updateLinkageRule({ code: row.code, enabled: row.enabled, typeId: normalizeTypeId(row) })
    ElMessage.success('已保存自动建单使用的售后类型')
    await loadLinkage()
  } catch (e) {
    ElMessage.error(`保存失败：${(e as Error).message || '请查看控制台'}`)
    await loadLinkage()
  } finally {
    savingLinkage.value = ''
  }
}

onMounted(() => {
  load()
  loadLinkage()
  loadTypes()
})
</script>

<template>
  <div class="module-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <div class="hd-title">
            <span class="title">板块管理</span>
            <span class="sub">一个开关同时控制菜单、接口与 Agent 工具</span>
          </div>
          <div class="hd-actions">
            <el-tag type="success" effect="plain">启用 {{ enabledCount }}</el-tag>
            <el-tag type="info" effect="plain">关闭 {{ disabledCount }}</el-tag>
            <el-tag type="warning" effect="plain">核心 {{ coreCount }}</el-tag>
            <el-button :loading="loading" text @click="load">刷新</el-button>
            <el-button :loading="resetting" @click="reset">恢复默认</el-button>
          </div>
        </div>
      </template>

      <el-alert type="info" :closable="false" show-icon class="tip">
        <p>
          关闭板块后：左侧菜单不再显示、该板块接口返回 404、对应 Agent 工具自动下架。
          数据不会被删除，重新打开即原样恢复。
        </p>
        <p>
          系统管理、基础设施、组织架构、平台设置是平台运行的基础（统计口径、白标、权限都依赖它），
          标记为「核心」且不可关闭。
        </p>
        <p v-if="dirtyCount > 0">
          当前有 {{ dirtyCount }} 个板块与默认值不同，可用「恢复默认」一键还原。
        </p>
      </el-alert>

      <el-table v-loading="loading" :data="rows" border stripe size="small" class="tbl">
        <el-table-column label="顺序" width="96" align="center">
          <template #default="{ row, $index }">
            <el-button
              size="small"
              text
              :disabled="$index === 0 || saving === row.code"
              title="上移"
              @click="move(row, -1)"
            >
              ↑
            </el-button>
            <el-button
              size="small"
              text
              :disabled="$index === rows.length - 1 || saving === row.code"
              title="下移"
              @click="move(row, 1)"
            >
              ↓
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="板块" min-width="170">
          <template #default="{ row }">
            <div class="name-line">
              <span class="name">{{ row.name }}</span>
              <el-tag v-if="row.core" type="warning" size="small" effect="plain">核心</el-tag>
            </div>
            <div class="code">{{ row.code }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="path" label="路径" width="110" />
        <el-table-column prop="description" label="说明" min-width="240" show-overflow-tooltip />
        <el-table-column label="关联" min-width="150">
          <template #default="{ row }">
            <div v-if="row.dependsOn?.length" class="rel">
              <span class="rel-label">依赖</span>
              <el-tag
                v-for="dep in row.dependsOn"
                :key="dep"
                size="small"
                effect="plain"
                class="rel-tag"
              >
                {{ rows.find((m) => m.code === dep)?.name || dep }}
              </el-tag>
            </div>
            <div v-if="!row.enabled && row.blockedBy?.length" class="rel blocked">
              <span class="rel-label">影响</span>
              <el-tag v-for="name in row.blockedBy" :key="name" type="danger" size="small" effect="plain">
                {{ name }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <el-tooltip :disabled="!row.core" content="核心板块不可关闭" placement="top">
              <el-switch
                :model-value="row.enabled"
                :loading="saving === row.code"
                :disabled="row.core"
                inline-prompt
                active-text="开"
                inactive-text="关"
                @change="toggle(row)"
              />
            </el-tooltip>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </el-card>

    <!-- 板块联动：触发条件满足时自动在「安装维修」建工单，默认全部关闭 -->
    <el-card shadow="never" class="linkage-card">
      <template #header>
        <div class="hd">
          <div class="hd-title">
            <span class="title">板块联动</span>
            <span class="sub">流程节点自动触发其他板块的单据 · 默认关闭，按需开启</span>
          </div>
          <div class="hd-actions">
            <el-button :loading="linkageLoading" text @click="loadLinkage">刷新</el-button>
          </div>
        </div>
      </template>

      <el-alert type="info" :closable="false" show-icon class="tip">
        <p>
          开启后，触发条件满足时系统会在「安装维修」里自动建一张「待派单」售后工单，
          备注里写明由哪条联动生成、关联的验收单/告警规则是什么。
        </p>
        <p>
          每条规则必须选定自动建单使用的售后类型（先在「安装维修 → 售后类型」里维护好）；
          规则依赖的板块被关闭时不会触发，也不能开启。
        </p>
      </el-alert>

      <el-table v-loading="linkageLoading" :data="linkageRows" border stripe size="small" class="tbl">
        <el-table-column label="规则" min-width="210">
          <template #default="{ row }">
            <div class="name-line">
              <span class="name">{{ row.name }}</span>
            </div>
            <div class="code">{{ row.code }}</div>
          </template>
        </el-table-column>
        <el-table-column label="说明 / 触发时机" min-width="300">
          <template #default="{ row }">
            <div class="rule-desc">{{ row.description }}</div>
            <div class="code">触发：{{ row.triggerDesc }}</div>
          </template>
        </el-table-column>
        <el-table-column label="自动建单类型" width="210">
          <template #default="{ row }">
            <el-select
              v-model="row.typeId"
              size="small"
              placeholder="选择售后类型"
              :loading="savingLinkage === row.code"
              :disabled="savingLinkage === row.code"
              class="!w-full"
              @change="changeLinkageType(row)"
            >
              <el-option
                v-for="t in typeOptions"
                :key="t.id"
                :label="t.status === 1 ? `${t.name}（已停用）` : t.name"
                :value="String(t.id)"
              />
            </el-select>
            <div v-if="row.typeName && !row.typeId" class="code">
              系统记录的类型：{{ row.typeName }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="依赖板块" min-width="130">
          <template #default="{ row }">
            <div class="rel">
              <el-tag
                v-for="name in row.dependsOnNames"
                :key="name"
                size="small"
                :type="row.disabledDependNames?.includes(name) ? 'danger' : 'info'"
                effect="plain"
              >
                {{ name }}{{ row.disabledDependNames?.includes(name) ? '（已关闭）' : '' }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="最近触发" min-width="210">
          <template #default="{ row }">
            <template v-if="row.lastTriggerTime">
              <div class="code">{{ formatDate(row.lastTriggerTime, 'YYYY-MM-DD HH:mm') }}</div>
              <div class="code" :class="{ 'danger-text': !!row.lastTriggerResult && row.lastTriggerResult.startsWith('失败') }">
                {{ row.lastTriggerResult }}
              </div>
            </template>
            <span v-else class="code">尚未触发</span>
            <div v-if="row.triggerCount > 0" class="code">累计成功 {{ row.triggerCount }} 次</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center" fixed="right">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled"
              :loading="savingLinkage === row.code"
              :disabled="savingLinkage === row.code"
              inline-prompt
              active-text="开"
              inactive-text="关"
              @change="toggleLinkage(row)"
            />
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<style lang="scss" scoped>
.module-page {
  padding: 16px;
}

.hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.hd-title {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;
}

.hd-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.title {
  font-size: 16px;
  font-weight: 600;
}

.sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.tip {
  margin-bottom: 12px;
}

.tip p {
  margin: 0 0 4px;
  line-height: 1.6;
}

.tip p:last-child {
  margin-bottom: 0;
}

.tbl {
  width: 100%;
}

.name-line {
  display: flex;
  align-items: center;
  gap: 6px;
}

.name {
  font-weight: 500;
}

.code {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.rel {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.rel + .rel {
  margin-top: 4px;
}

.rel-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.rel-tag {
  margin: 0;
}

.blocked .rel-label {
  color: var(--el-color-danger);
}

.linkage-card {
  margin-top: 16px;
}

.rule-desc {
  line-height: 1.6;
  color: var(--el-text-color-primary);
}

.danger-text {
  color: var(--el-color-danger);
}
</style>