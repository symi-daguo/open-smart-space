<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="space3d-page" data-testid="space3d-page">
    <!-- ============ 顶部栏 ============ -->
    <header class="space3d-top">
      <div class="space3d-brand">
        <Icon icon="ep:box" :size="18" />
        <div class="space3d-brand__text">
          <b>3D 空间</b>
          <small>空间包导入、查看、绑定与场景联动</small>
        </div>
      </div>

      <el-select
        v-model="currentId"
        placeholder="选择空间包"
        class="!w-240px"
        data-testid="space3d-package-select"
        @change="handleSelectPackage"
      >
        <el-option v-for="pkg in packages" :key="pkg.id" :label="`${pkg.title}（${pkg.packageKey} v${pkg.version}）`" :value="pkg.id" />
      </el-select>

      <el-radio-group v-model="mode" size="small" @change="handleModeChange">
        <el-radio-button value="model" data-testid="space3d-mode-model">完整模型</el-radio-button>
        <el-radio-button value="marker" data-testid="space3d-mode-marker">轻量标记</el-radio-button>
      </el-radio-group>

      <el-switch
        v-model="shellVisible"
        active-text="墙体"
        data-testid="space3d-shell-toggle"
        @change="handleShellToggle"
      />

      <div class="space3d-tools">
        <el-button
          plain
          data-testid="space3d-agent-guide"
          @click="guideVisible = true"
        >
          <Icon icon="ep:guide" class="mr-5px" /> Agent 接管指南
        </el-button>
        <el-button
          type="primary"
          plain
          :loading="importing"
          v-hasPermi="['saas:iot:space3d:import']"
          @click="triggerImport"
        >
          <Icon icon="ep:upload-filled" class="mr-5px" /> 导入 ZIP
        </el-button>
        <el-button
          :disabled="!current"
          :loading="exporting"
          v-hasPermi="['saas:iot:space3d:export']"
          data-testid="space3d-export"
          @click="handleExport"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
        <el-button :loading="loading" @click="loadPackages">
          <Icon icon="ep:refresh" class="mr-5px" /> 刷新
        </el-button>
        <input
          ref="fileInputRef"
          type="file"
          accept=".zip"
          style="display: none"
          data-testid="space3d-import-input"
          @change="handleImportFile"
        />
      </div>
    </header>

    <!-- 导入 / 错误诊断 -->
    <el-alert
      v-if="errorMsg"
      type="error"
      :closable="true"
      show-icon
      class="space3d-alert"
      data-testid="space3d-error"
      @close="errorMsg = ''"
      :title="errorMsg"
    />
    <div v-if="importStatus" class="space3d-import-status" data-testid="space3d-import-status">
      {{ importStatus }}
    </div>

    <div class="space3d-body">
      <!-- ============ 左侧：包列表 ============ -->
      <aside class="space3d-packages">
        <div class="side-title">空间包（{{ packages.length }}）</div>
        <div v-if="!packages.length" class="empty-hint empty-action">
          <span>暂无空间包</span>
          <el-button
            v-hasPermi="['saas:iot:space3d:import']"
            link
            type="primary"
            :loading="importing"
            data-testid="space3d-empty-import"
            @click="triggerImport"
          >
            导入 ZIP 开始
          </el-button>
        </div>
        <div
          v-for="pkg in packages"
          :key="pkg.id"
          class="package-card"
          :class="{ active: currentId === pkg.id }"
          @click="selectPackage(pkg.id)"
        >
          <div class="package-title">{{ pkg.title }}</div>
          <div class="package-sub">{{ pkg.packageKey }} · v{{ pkg.version }}</div>
          <div class="package-tags">
            <el-tag size="small" effect="plain">{{ pkg.kind || '—' }}</el-tag>
            <el-tag size="small" type="info" effect="plain">对象 {{ pkg.stats?.objectCount ?? '—' }}</el-tag>
          </div>
          <div class="package-time">
            {{ pkg.importedAt ? formatDate(pkg.importedAt, 'YYYY-MM-DD HH:mm') : '—' }}
            <el-button
              link
              type="danger"
              size="small"
              class="package-delete"
              v-hasPermi="['saas:iot:space3d:delete']"
              @click.stop="handleDelete(pkg)"
            >
              删除
            </el-button>
          </div>
        </div>
      </aside>

      <!-- ============ 主区：统计 + 视口 ============ -->
      <section class="space3d-main">
        <div class="stat-row" data-testid="space3d-stats">
          <div class="stat-card">
            <div class="stat-label">对象总数</div>
            <div class="stat-value">{{ stats.objectCount }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">物理设备</div>
            <div class="stat-value">{{ stats.physical }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">虚拟灯组</div>
            <div class="stat-value">{{ stats.virtual }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">分区</div>
            <div class="stat-value">{{ stats.zoneCount }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">房间</div>
            <div class="stat-value">{{ stats.roomCount }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">场景</div>
            <div class="stat-value">{{ stats.sceneCount }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">模型定义</div>
            <div class="stat-value">{{ stats.modelCount }}</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">GLB 已加载</div>
            <div class="stat-value">{{ stats.glbLoaded }}<span class="stat-sub"> / 请求 {{ stats.glbRequested }}</span></div>
          </div>
        </div>

        <div v-if="current" class="shell-bar" data-testid="space3d-shell-bar">
          <div class="shell-bar__line">
            <span class="shell-bar__tag" :class="`is-${shellSource}`" data-testid="space3d-shell-label">
              {{ shellLabel }}
            </span>
            <span v-if="shellSource !== 'none'" class="shell-bar__desc">
              {{ shellWallCount }} 段墙边 · {{ shellZoneCount }} 个分区边界 · 墙高 {{ shellHeight }} m
            </span>
            <span v-else class="shell-bar__warn">
              当前包没有墙体/分区边界，视口仅显示对象与参考网格；请补 zones[].bounds 或 manifest.shell 后重新导入，或联系项目方定制 3D 空间
            </span>
          </div>
          <div class="shell-bar__line shell-bar__handoff" data-testid="space3d-handoff-label">
            <el-tag size="small" :type="handoff?.ready ? 'success' : 'warning'" effect="light">
              {{ handoff?.ready ? '物理对象已全部绑定' : `待绑定物理对象 ${handoff?.objects?.unboundPhysical ?? '—'} 个` }}
            </el-tag>
            <span class="shell-bar__desc">
              已绑定 {{ handoff?.objects?.boundPhysical ?? 0 }}/{{ handoff?.objects?.physical ?? 0 }} · 场景 {{ handoff?.scenes?.bound ?? 0 }}/{{ handoff?.scenes?.total ?? 0 }} · 动作映射 {{ handoff?.scenes?.mappedActions ?? 0 }}/{{ handoff?.scenes?.totalActions ?? 0 }} · 变换覆盖 {{ handoff?.transformOverrides ?? 0 }}
            </span>
            <el-button
              v-if="(handoff?.objects?.unboundPhysical ?? 0) > 0"
              link
              type="primary"
              size="small"
              data-testid="space3d-focus-unbound"
              @click="focusUnbound"
            >
              查看待绑定对象
            </el-button>
          </div>
        </div>

        <div v-if="current?.scaleMode === 'display'" class="scale-hint">展示布局，非 1:1 实景</div>

        <div ref="canvasHostRef" class="space3d-canvas" data-testid="space3d-canvas">
          <!-- WebGL2 不可用 / 上下文丢失降级空态：仅替换视口区，侧栏列表与 2D 统计仍可用 -->
          <div v-if="webglFallback" class="canvas-empty canvas-fallback" data-testid="space3d-webgl-fallback">
            <div class="canvas-empty__card">
              <Icon icon="ep:warning" :size="30" class="canvas-fallback__icon" />
              <b>{{ webglFallback.title }}</b>
              <span>{{ webglFallback.body }}</span>
              <span class="canvas-fallback__hint">{{ webglFallback.hint }}</span>
              <div class="canvas-empty__actions">
                <el-button
                  type="primary"
                  plain
                  :loading="retrying"
                  data-testid="space3d-webgl-retry"
                  @click="retryStage"
                >
                  {{ webglFallback.retryLabel }}
                </el-button>
              </div>
              <div v-if="webglReason" class="canvas-fallback__reason" data-testid="space3d-webgl-reason">
                {{ webglReason }}
              </div>
            </div>
          </div>
          <div v-else-if="!current" class="canvas-empty">
            <div class="canvas-empty__card" data-testid="space3d-canvas-empty">
              <Icon icon="ep:box" :size="30" />
              <b>请选择或导入一个空间包</b>
              <span>提供分区边界即可自动生成墙体；也可用 shell.walls 或 shell.glb 还原更精确的户型。</span>
              <div class="canvas-empty__actions">
                <el-button
                  v-hasPermi="['saas:iot:space3d:import']"
                  type="primary"
                  :loading="importing"
                  data-testid="space3d-canvas-import"
                  @click="triggerImport"
                >
                  导入空间包 ZIP
                </el-button>
                <el-button @click="guideVisible = true">查看 Agent 接管指南</el-button>
              </div>
            </div>
          </div>
          <div v-else-if="loadingDetail" class="canvas-empty">正在加载空间包…</div>
        </div>
      </section>

      <!-- ============ 右侧：对象 / 场景 ============ -->
      <aside class="space3d-side">
        <el-tabs v-model="sideTab" class="space3d-tabs">
          <el-tab-pane label="对象" name="object">
            <div class="filter-row">
              <el-select v-model="filterRoomId" placeholder="全部房间" clearable class="!w-120px" @change="applyFilter">
                <el-option v-for="r in roomOptions" :key="r.id" :label="r.name" :value="r.id" />
              </el-select>
              <el-select v-model="filterZoneId" placeholder="全部分区" clearable class="!w-120px" @change="applyFilter">
                <el-option v-for="z in zoneOptions" :key="z.id" :label="z.name" :value="z.id" />
              </el-select>
            </div>

            <div class="status-filter" data-testid="space3d-status-filter">
              <button
                v-for="item in statusFilterOptions"
                :key="item.value"
                type="button"
                class="status-chip"
                :class="{ active: statusFilter === item.value, 'is-warn': item.value === 'unbound' && item.count > 0 }"
                :data-testid="`space3d-status-${item.value}`"
                @click="setStatusFilter(item.value)"
              >
                {{ item.label }}<span class="status-chip__count">{{ item.count }}</span>
              </button>
            </div>

            <div class="object-list" data-testid="space3d-object-list">
              <div
                v-for="obj in filteredObjects"
                :key="obj.objectId"
                class="object-item"
                :class="{ active: selectedObjectId === obj.objectId }"
                data-testid="space3d-object-item"
                @click="selectObject(obj.objectId)"
              >
                <div class="object-main">
                  <span class="object-name">{{ obj.name }}</span>
                  <el-tag
                    size="small"
                    :type="isVirtualObject(obj) ? 'info' : obj.binding?.bindStatus ? 'success' : 'warning'"
                    effect="light"
                  >
                    {{ isVirtualObject(obj) ? '虚拟灯组' : obj.binding?.bindStatus ? obj.binding.entityId : '未绑定' }}
                  </el-tag>
                </div>
                <div class="object-sub">
                  {{ obj.room || '未命名房间' }}
                  <span v-if="!isVirtualObject(obj) && !obj.assetRef"> · 标记</span>
                </div>
              </div>
              <div v-if="!filteredObjects.length" class="empty-hint empty-action">
                <span>当前筛选下没有对象</span>
                <el-button
                  v-if="hasActiveObjectFilter"
                  link
                  type="primary"
                  data-testid="space3d-clear-filter"
                  @click="clearObjectFilters"
                >
                  清除筛选
                </el-button>
              </div>
            </div>

            <SelectedPanel
              v-if="selectedObject"
              :package-id="current!.id"
              :object="selectedObject"
              @reload="reloadDetail"
            />
          </el-tab-pane>

          <el-tab-pane label="场景" name="scene">
            <ScenePanel
              v-if="current"
              :package-id="current.id"
              :scenes="current.scenes"
              :instance-options="instanceOptions"
              @reload="reloadDetail"
            />
          </el-tab-pane>
        </el-tabs>
      </aside>
    </div>

    <el-dialog
      v-model="guideVisible"
      title="Agent 接管指南"
      width="760px"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <div class="agent-guide" data-testid="space3d-agent-guide-content">
        <p class="agent-guide__lead">
          外部 Agent 建议先通过 MCP 调用 <code>workspace.guide</code> 获取全板块流程，再用 <code>package.get</code> 读取 handoff 并按顺序接管。
          平台 MCP 端点：<code>/admin-api/saas/agent/mcp</code>（请求头 <code>X-Api-Key</code> + <code>tenant-id</code>）。
        </p>
        <el-input
          v-model="guideText"
          type="textarea"
          :rows="14"
          readonly
          class="agent-guide__text"
          data-testid="space3d-agent-guide-text"
        />
        <div v-if="handoff?.nextActions?.length" class="agent-guide__actions">
          <div class="agent-guide__title">当前包下一步</div>
          <div v-for="item in handoff.nextActions" :key="item.step" class="agent-guide__step">
            <b>{{ item.step }}. {{ item.action }}</b>
            <span>{{ item.reason }}</span>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="guideVisible = false">关闭</el-button>
        <el-button type="primary" data-testid="space3d-agent-copy" @click="handleCopyGuide">复制指南</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, reactive, ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  getSpace3dPackagePage,
  getSpace3dPackageDetail,
  importSpace3dPackage,
  deleteSpace3dPackage,
  exportSpace3dPackage,
  fetchSpace3dAssetBuffer,
  type Space3dObject,
  type Space3dPackage,
  type Space3dPackageDetail
} from '@/api/saas/iot/space3d'
import { getInstanceSimpleList } from '@/api/saas/iot/instance'
import { Space3dStage, type Space3dViewMode } from './Space3dStage'
import { fallbackCopy, isFallbackState, type WebglStageState } from './webglSupport'
import SelectedPanel from './SelectedPanel.vue'
import ScenePanel from './ScenePanel.vue'

defineOptions({ name: 'SaasIotSpace3d' })

useTitle('3D 空间')

const message = useMessage()

// ============ 状态 ============

const loading = ref(false)
const loadingDetail = ref(false)
const importing = ref(false)
const exporting = ref(false)
const packages = ref<Space3dPackage[]>([])
const current = ref<Space3dPackageDetail | null>(null)
const currentId = ref<number | undefined>(undefined)
const mode = ref<Space3dViewMode>('model')
const shellVisible = ref(true)
const guideVisible = ref(false)
const sideTab = ref<'object' | 'scene'>('object')
const selectedObjectId = ref<string | null>(null)

const errorMsg = ref('')
const importStatus = ref('')

// WebGL2 探测 / 上下文丢失降级状态；降级时空态只替换视口区，侧栏与 2D 数据保留可用
const webglState = ref<WebglStageState>('ok')
const webglReason = ref('')
const retrying = ref(false)
const webglFallback = computed(() =>
  isFallbackState(webglState.value) ? fallbackCopy(webglState.value as Exclude<WebglStageState, 'ok'>) : null
)

const filterRoomId = ref('')
const filterZoneId = ref('')
type ObjectStatusFilter = 'all' | 'unbound' | 'bound' | 'virtual'
const statusFilter = ref<ObjectStatusFilter>('all')

const instanceOptions = ref<{ id: number; name: string }[]>([])

const fileInputRef = ref<HTMLInputElement>()
const canvasHostRef = ref<HTMLElement>()
let stage: Space3dStage | null = null

const stageStats = reactive({
  glbRequested: 0,
  glbLoaded: 0,
  objectCount: 0,
  shellSource: '',
  shellWallCount: 0,
  shellZoneCount: 0
})

// ============ 墙体 / Agent 接管派生 ============

const handoff = computed(() => current.value?.handoff || null)
const shellInfo = computed(() => current.value?.shell || null)
// 视口实际生效的壳层来源优先（例如壳层 GLB 加载失败会自动回退为分区边界）
const shellSource = computed(() => stageStats.shellSource || shellInfo.value?.source || 'none')
const shellWallCount = computed(() =>
  stageStats.shellSource ? stageStats.shellWallCount : (shellInfo.value?.wallCount ?? 0)
)
const shellZoneCount = computed(() =>
  stageStats.shellSource ? stageStats.shellZoneCount : (shellInfo.value?.zoneWithBounds ?? 0)
)
const shellHeight = computed(() => shellInfo.value?.heightM ?? 2.8)
const shellLabel = computed(() => {
  const map: Record<string, string> = {
    zone_bounds: '墙体：按分区边界自动生成',
    shell_walls: '墙体：自定义墙段',
    shell_glb: '墙体：壳层 GLB',
    none: '墙体：未检测到'
  }
  return map[shellSource.value] || `墙体：${shellInfo.value?.label || shellSource.value}`
})

const guideText = computed(() => {
  const pkg = current.value
  const lines: string[] = []
  lines.push('【Agent 接管指南 · 3D 空间包】')
  lines.push('平台 MCP 端点：/admin-api/saas/agent/mcp（JSON-RPC 2.0，无会话）')
  lines.push('请求头：X-Api-Key: sk-... / tenant-id: 1 / MCP-Protocol-Version: <协议版本，可省略自动协商，支持列表见 server/discover>')
  lines.push('先调用 workspace.guide 获取全板块工具与流程；当前可用工具以 tools/list 返回结果为准。')
  lines.push('')
  if (pkg) {
    lines.push(`空间包：${pkg.title}（packageKey=${pkg.packageKey}，version=${pkg.version}，id=${pkg.id}）`)
    lines.push(`墙体来源：${shellLabel.value}（source=${shellSource.value}，${shellWallCount.value} 段，${shellZoneCount.value} 个分区边界，墙高 ${shellHeight.value}m）`)
    if (shellSource.value === 'none') {
      lines.push('注意：当前包没有墙体/分区边界，3D 视口只显示对象与参考网格；请补 zones[].bounds（{x0,z0,x1,z1}，单位米）或 manifest.shell（shell.glb / shell.walls）后重新导入，或联系项目方定制 3D 空间。')
    }
  }
  lines.push('')
  lines.push('接管步骤：')
  lines.push('1. package.list 找到 packageId；package.get 读取 package / objects / scenes / shell / handoff。')
  lines.push('2. iot.instance.query 与 device.query 确认目标实例和实体。')
  lines.push('3. binding.propose 生成候选与差距；人工确认后再 binding.set（禁止自动提交低置信度或域不匹配的候选）。')
  lines.push('4. object.transform 调整 position / rotY / scale；保存后重新 package.get 回读确认。')
  lines.push('5. scene.bind 绑定本地场景或 HA 原生 scene；scene.activate 先 dryRun=true 校验，再经人工确认执行。')
  lines.push('6. 校准完成后由管理员在 3D 空间页导出包含 anchors 与 checksums 的新 ZIP。')
  const h = handoff.value
  if (h) {
    lines.push('')
    lines.push(`当前进度：ready=${h.ready}；物理对象 ${h.objects?.boundPhysical ?? 0}/${h.objects?.physical ?? 0}，待绑定 ${h.objects?.unboundPhysical ?? 0}；`
      + `场景 ${h.scenes?.bound ?? 0}/${h.scenes?.total ?? 0}；动作映射 ${h.scenes?.mappedActions ?? 0}/${h.scenes?.totalActions ?? 0}；变换覆盖 ${h.transformOverrides ?? 0}`)
    if (h.nextActions?.length) {
      lines.push('下一步：')
      h.nextActions.forEach((a) => lines.push(`  ${a.step}. ${a.action}（${a.tool}）：${a.reason}`))
    }
  }
  lines.push('')
  lines.push('边界：模型库 / 样板间资产不随开源代码分发；开源只包含包格式、校验、渲染与绑定能力，可按需联系项目方定制 3D 空间包。')
  lines.push('所有操作以工具真实返回为准；失败不得编造成功；写操作前说明影响并等待人工确认。')
  return lines.join('\n')
})

const handleShellToggle = () => {
  stage?.setShellVisible(shellVisible.value)
}

const handleCopyGuide = async () => {
  const text = guideText.value
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text)
    } else {
      const textarea = document.createElement('textarea')
      textarea.value = text
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
    }
    message.success('已复制到剪贴板')
  } catch {
    message.warning('复制失败，请手动选择文本框内容复制')
  }
}

// ============ 统计派生 ============

const stats = computed(() => {
  const objects = current.value?.objects || []
  const rooms = new Set(objects.map((o) => o.roomId).filter(Boolean))
  const zones = new Set(objects.map((o) => o.zoneId).filter(Boolean))
  const scenes = current.value?.scenes || []
  // 优先使用后端 manifest.stats 对账值；缺失时回退对象派生计算
  const ms: Record<string, any> = (current.value as any)?.manifest?.stats || {}
  const num = (v: any) => (typeof v === 'number' && Number.isFinite(v) ? v : undefined)
  return {
    objectCount: num(ms.object_count) ?? objects.length,
    physical: num(ms.physical_device_count) ?? objects.filter((o) => o.objectType !== 'virtual_light_group').length,
    virtual: num(ms.virtual_light_group_count) ?? objects.filter((o) => o.objectType === 'virtual_light_group').length,
    roomCount: num(ms.room_count) ?? rooms.size,
    zoneCount: num(ms.zone_count) ?? zones.size,
    sceneCount: num(ms.scene_count) ?? scenes.length,
    modelCount: num(ms.model_count) ?? objects.filter((o) => o.assetRef).length,
    glbRequested: stageStats.glbRequested,
    glbLoaded: stageStats.glbLoaded
  }
})

const roomOptions = computed(() => {
  const map = new Map<string, string>()
  ;(current.value?.objects || []).forEach((o) => {
    if (o.roomId) map.set(o.roomId, o.room || o.roomId)
  })
  return Array.from(map.entries()).map(([id, name]) => ({ id, name }))
})

const zoneOptions = computed(() => {
  const map = new Map<string, string>()
  ;(current.value?.objects || []).forEach((o) => {
    if (o.zoneId) map.set(o.zoneId, o.zoneName || o.zoneId)
  })
  return Array.from(map.entries()).map(([id, name]) => ({ id, name }))
})

const isVirtualObject = (obj: Space3dObject) => obj.objectType === 'virtual_light_group'

const bindingCounts = computed(() => {
  const objects = current.value?.objects || []
  const virtual = objects.filter(isVirtualObject).length
  const physical = objects.length - virtual
  const bound = objects.filter((o) => !isVirtualObject(o) && !!o.binding?.bindStatus).length
  return { all: objects.length, unbound: Math.max(0, physical - bound), bound, virtual }
})

const statusFilterOptions = computed<{ value: ObjectStatusFilter; label: string; count: number }[]>(() => [
  { value: 'all', label: '全部', count: bindingCounts.value.all },
  { value: 'unbound', label: '待绑定', count: bindingCounts.value.unbound },
  { value: 'bound', label: '已绑定', count: bindingCounts.value.bound },
  { value: 'virtual', label: '虚拟灯组', count: bindingCounts.value.virtual }
])

const hasActiveObjectFilter = computed(() =>
  !!filterRoomId.value || !!filterZoneId.value || statusFilter.value !== 'all'
)

const filteredObjects = computed(() =>
  (current.value?.objects || []).filter((o) => {
    if (filterRoomId.value && o.roomId !== filterRoomId.value) return false
    if (filterZoneId.value && o.zoneId !== filterZoneId.value) return false
    if (statusFilter.value === 'unbound' && (isVirtualObject(o) || o.binding?.bindStatus)) return false
    if (statusFilter.value === 'bound' && (isVirtualObject(o) || !o.binding?.bindStatus)) return false
    if (statusFilter.value === 'virtual' && !isVirtualObject(o)) return false
    return true
  })
)

const selectedObject = computed(() =>
  current.value?.objects.find((o) => o.objectId === selectedObjectId.value) || null
)

// ============ 数据加载 ============

const loadPackages = async () => {
  loading.value = true
  errorMsg.value = ''
  try {
    const res: any = await getSpace3dPackagePage({ pageNo: 1, pageSize: 50 })
    packages.value = res?.list || []
    if (!currentId.value && packages.value.length) {
      await selectPackage(packages.value[0].id)
    }
  } catch (err: any) {
    errorMsg.value = err?.message || '空间包列表加载失败'
  } finally {
    loading.value = false
  }
}

const selectPackage = async (id: number) => {
  currentId.value = id
  await loadDetail(id)
}

const handleSelectPackage = async (id: number) => {
  if (id) await selectPackage(id)
}

const loadDetail = async (id: number) => {
  loadingDetail.value = true
  errorMsg.value = ''
  stageStats.shellSource = ''
  stageStats.shellWallCount = 0
  stageStats.shellZoneCount = 0
  try {
    const res: any = await getSpace3dPackageDetail(id)
    current.value = res
    selectedObjectId.value = null
    sideTab.value = 'object'
    filterRoomId.value = ''
    filterZoneId.value = ''
    statusFilter.value = 'all'
    stage?.setFilter({})
    await stage?.setPackage(res, mode.value)
    stage?.setShellVisible(shellVisible.value)
  } catch (err: any) {
    errorMsg.value = err?.message || '空间包详情加载失败'
  } finally {
    loadingDetail.value = false
  }
}

/** 面板变更后回读详情，同步本地与视口变换（不整包重建，避免重复拉取 GLB） */
const reloadDetail = async () => {
  if (!current.value) return
  try {
    const res: any = await getSpace3dPackageDetail(current.value.id)
    current.value = res
    res.objects?.forEach((obj: Space3dObject) => {
      stage?.applyTransformToNode(obj.objectId, obj.transform)
    })
  } catch (err: any) {
    errorMsg.value = err?.message || '刷新详情失败'
  }
}

// ============ 视口 ============

const initStage = async () => {
  if (!canvasHostRef.value) return
  webglState.value = 'ok'
  webglReason.value = ''
  stage = new Space3dStage(canvasHostRef.value, {
    onPick: (objectId) => {
      selectedObjectId.value = objectId
      stage?.select(objectId)
    },
    onStats: (s) => {
      stageStats.glbRequested = s.glbRequested
      stageStats.glbLoaded = s.glbLoaded
      stageStats.objectCount = s.objectCount
      stageStats.shellSource = s.shellSource || ''
      stageStats.shellWallCount = s.shellWallCount || 0
      stageStats.shellZoneCount = s.shellZoneCount || 0
    },
    onError: (messageText) => {
      errorMsg.value = messageText
    },
    onFallback: (state, reason) => {
      webglState.value = state
      webglReason.value = reason || ''
    }
  })
  stage.setAssetFetcher((path) => {
    if (!current.value) return Promise.reject(new Error('空间包未加载'))
    return fetchSpace3dAssetBuffer(current.value.id, path)
  })
  await stage.init()
  if (current.value) {
    await stage.setPackage(current.value, mode.value)
    stage.setShellVisible(shellVisible.value)
  }
}

const handleModeChange = async () => {
  if (!current.value) return
  await stage?.setMode(mode.value)
}

const applyFilter = () => {
  stage?.setFilter({ roomId: filterRoomId.value || undefined, zoneId: filterZoneId.value || undefined })
}

const setStatusFilter = (value: ObjectStatusFilter) => {
  statusFilter.value = value
}

const clearObjectFilters = () => {
  filterRoomId.value = ''
  filterZoneId.value = ''
  statusFilter.value = 'all'
  applyFilter()
}

/** 从汇总条一键跳到右侧待绑定物理对象列表（对应外部 Agent 接管的下一步） */
const focusUnbound = () => {
  sideTab.value = 'object'
  filterRoomId.value = ''
  filterZoneId.value = ''
  statusFilter.value = 'unbound'
  applyFilter()
}

const selectObject = (objectId: string) => {
  selectedObjectId.value = objectId
  stage?.select(objectId)
}

// ============ 导入 / 导出 / 删除 ============

const triggerImport = () => fileInputRef.value?.click()

const handleImportFile = async (e: Event) => {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  importing.value = true
  importStatus.value = `正在导入「${file.name}」…`
  errorMsg.value = ''
  try {
    const formData = new FormData()
    formData.append('file', file)
    const res: any = await importSpace3dPackage(formData)
    const detail = res?.data
    message.success('空间包导入成功')
    importStatus.value = `已导入「${detail?.title || file.name}」`
    await loadPackages()
    if (detail?.id) await selectPackage(detail.id)
  } catch (err: any) {
    errorMsg.value = err?.message || '空间包导入失败'
    importStatus.value = ''
  } finally {
    importing.value = false
    if (input) input.value = ''
  }
}

const handleExport = async () => {
  if (!current.value) return
  exporting.value = true
  try {
    const blob: any = await exportSpace3dPackage(current.value.id)
    const fileName = `${current.value.packageKey}-${current.value.version}.zip`
    // 延迟释放 Blob URL，避免下载链接尚未完成回收（v1.0.13 经验）
    const url = URL.createObjectURL(blob instanceof Blob ? blob : new Blob([blob]))
    const a = document.createElement('a')
    a.href = url
    a.download = fileName
    a.click()
    setTimeout(() => URL.revokeObjectURL(url), 1500)
    message.success(`已导出 ${fileName}`)
  } catch (err: any) {
    errorMsg.value = err?.message || '空间包导出失败'
  } finally {
    exporting.value = false
  }
}

const handleDelete = async (pkg: Space3dPackage) => {
  await message.delConfirm(`确定删除空间包「${pkg.title}」吗？绑定与变换记录会一并清除。`)
  await deleteSpace3dPackage(pkg.id)
  message.success('删除成功')
  if (currentId.value === pkg.id) {
    current.value = null
    currentId.value = undefined
    selectedObjectId.value = null
    stage?.clear()
  }
  await loadPackages()
}

// ============ 生命周期 ============

/** 实例下拉：独立加载，失败不阻断页面；兼容数组 / {data} / {list} 响应形状 */
const loadInstanceOptions = async () => {
  try {
    const raw: any = await getInstanceSimpleList()
    const list = Array.isArray(raw) ? raw : raw?.data || raw?.list || []
    instanceOptions.value = (list || []).map((i: any) => ({ id: i.id, name: i.name }))
  } catch {
    instanceOptions.value = []
  }
}

/** 视口初始化：失败只在视口区显示中文错误，不阻断实例列表与页面操作 */
const initStageSafe = async () => {
  try {
    await initStage()
  } catch (err: any) {
    errorMsg.value = err?.message || '3D 视口初始化失败'
  }
}

/** 降级空态重试：销毁旧舞台后重新初始化；若 WebGL2 仍不可用，会再次进入降级空态 */
const retryStage = async () => {
  retrying.value = true
  try {
    stage?.dispose()
    stage = null
    await initStageSafe()
  } finally {
    retrying.value = false
  }
}

onMounted(() => {
  void loadPackages()
  void loadInstanceOptions()
  void initStageSafe()
})

onBeforeUnmount(() => {
  stage?.dispose()
  stage = null
})
</script>

<style lang="scss" scoped>
.space3d-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: calc(100vh - 120px);
  min-height: 560px;
}

.space3d-top {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 12px 16px;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 12px;
}

.space3d-brand {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--text-primary, var(--color-palette-17407f));
}

.space3d-brand__text {
  b {
    display: block;
    font-size: 15px;
  }
  small {
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.space3d-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.space3d-alert {
  border-radius: 10px;
}

.space3d-import-status {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  padding: 0 4px;
}

.space3d-body {
  display: grid;
  grid-template-columns: 260px 1fr 320px;
  gap: 12px;
  flex: 1;
  min-height: 0;
}

.space3d-packages,
.space3d-side {
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 12px;
  padding: 12px;
  overflow: auto;
}

.side-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 10px;
}

.empty-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.6;
  padding: 12px 4px;
}

.empty-action {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 8px;
}

.package-card {
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 10px;
  padding: 10px;
  margin-bottom: 10px;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease;

  &.active {
    border-color: var(--el-color-primary, var(--color-palette-1d6ce0));
    background: rgba(29, 108, 224, 0.06);
  }
}

.package-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.package-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin: 3px 0 6px;
}

.package-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.package-time {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 6px;
}

.space3d-main {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 0;
  min-height: 0;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(8, 1fr);
  gap: 10px;
}

.stat-card {
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 10px;
  padding: 10px 12px;
}

.stat-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat-value {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.stat-sub {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.shell-bar {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 9px 12px;
  margin-bottom: 8px;
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 10px;
  background: var(--el-fill-color-lighter, var(--color-palette-f7f9fc));
}

.shell-bar__line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.shell-bar__tag {
  font-size: 12px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(29, 108, 224, 0.1);
  color: var(--el-color-primary, var(--color-palette-1d6ce0));

  &.is-none {
    background: rgba(230, 162, 60, 0.14);
    color: var(--color-palette-b88230);
  }
}

.shell-bar__desc {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-6b7a90));
}

.shell-bar__warn {
  font-size: 12px;
  color: var(--color-palette-b88230);
  line-height: 1.5;
}

.agent-guide__lead {
  margin: 0 0 10px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-primary, var(--color-palette-334155));

  code {
    padding: 1px 5px;
    border-radius: 4px;
    background: var(--el-fill-color-light, var(--color-palette-f1f5f9));
    font-size: 12px;
  }
}

.agent-guide__text {
  :deep(.el-textarea__inner) {
    font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    font-size: 12px;
    line-height: 1.55;
  }
}

.agent-guide__actions {
  margin-top: 12px;
}

.agent-guide__title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 6px;
}

.agent-guide__step {
  display: flex;
  gap: 8px;
  font-size: 12px;
  line-height: 1.5;
  padding: 4px 0;
  color: var(--text-secondary, var(--color-palette-475569));

  b {
    flex: none;
    color: var(--text-primary, var(--color-palette-1e293b));
  }
}

.scale-hint {
  font-size: 12px;
  color: var(--color-palette-b8860b);
  padding: 0 4px;
}

.space3d-canvas {
  position: relative;
  flex: 1;
  min-height: 320px;
  background: linear-gradient(180deg, var(--color-palette-f3f6fb) 0%, var(--color-palette-eef2f8) 100%);
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 12px;
  overflow: hidden;
}

.canvas-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.canvas-empty__card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  max-width: 440px;
  text-align: center;

  b {
    font-size: 15px;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  span {
    font-size: 12px;
    line-height: 1.6;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.canvas-empty__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin-top: 4px;
}

.canvas-fallback {
  background: rgba(255, 255, 255, 0.72);
}

.canvas-fallback__icon {
  color: var(--color-palette-e6a23c);
}

.canvas-fallback__hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-6b7a90));
}

.canvas-fallback__reason {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.5;
  word-break: break-word;
}

@media (max-width: 520px) {
  .canvas-fallback .canvas-empty__card {
    max-width: 100%;
    padding: 0 4px;
  }
  .canvas-fallback__hint,
  .canvas-fallback__reason {
    font-size: 11px;
  }
}

.filter-row {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}

.status-filter {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}

.status-chip {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px 9px;
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 999px;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  color: var(--text-secondary, var(--color-palette-6b7a90));
  font-size: 12px;
  line-height: 1.5;
  cursor: pointer;
  transition: border-color 0.16s ease, color 0.16s ease, background 0.16s ease;

  &:hover {
    border-color: var(--el-color-primary-light-5, var(--color-palette-7aa7ea));
    color: var(--el-color-primary, var(--color-palette-1d6ce0));
  }

  &.is-warn:not(.active) {
    border-color: var(--color-palette-e6a23c);
    color: var(--color-palette-b88230);
    background: rgba(230, 162, 60, 0.08);
  }

  &.active {
    border-color: var(--el-color-primary, var(--color-palette-1d6ce0));
    color: var(--el-color-primary, var(--color-palette-1d6ce0));
    background: rgba(29, 108, 224, 0.08);
    font-weight: 600;
  }
}

.status-chip__count {
  margin-left: 2px;
  font-variant-numeric: tabular-nums;
}

.object-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 320px;
  overflow: auto;
  margin-bottom: 12px;
}

.object-item {
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 10px;
  padding: 8px 10px;
  cursor: pointer;

  &.active {
    border-color: var(--el-color-primary, var(--color-palette-1d6ce0));
    background: rgba(29, 108, 224, 0.06);
  }
}

.object-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.object-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.object-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 3px;
}

.space3d-tabs {
  :deep(.el-tabs__content) {
    overflow: auto;
  }
}

@media (max-width: 1100px) {
  .space3d-body {
    grid-template-columns: 220px 1fr 280px;
  }
  .stat-row {
    grid-template-columns: repeat(4, 1fr);
  }
}

@media (max-width: 820px) {
  .space3d-body {
    grid-template-columns: 1fr;
    overflow: auto;
  }
  .space3d-packages,
  .space3d-side {
    max-height: 320px;
  }
}

@media (max-width: 520px) {
  .stat-row {
    grid-template-columns: repeat(2, 1fr);
  }
  .space3d-top {
    gap: 8px;
  }
}
</style>
