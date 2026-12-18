<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as ModuleApi from '@/api/saas/module'
import type { ModuleVO } from '@/api/saas/module'
import { invalidateModuleCache } from '@/utils/moduleFilter'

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

onMounted(load)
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
</style>