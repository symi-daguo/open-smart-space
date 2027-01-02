<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <aside class="analysis-panel" data-testid="analysis-panel">
    <div class="ap-head">
      <span class="ap-title">专业分析</span>
      <el-button link size="small" @click="emit('close')">收起</el-button>
    </div>

    <el-tabs v-model="tab" class="ap-tabs">
      <!-- ==================== 照度模拟 ==================== -->
      <el-tab-pane label="照度模拟" name="illuminance">
        <div class="ap-run">
          <el-button
            type="primary"
            size="small"
            :loading="illumLoading"
            :disabled="!props.items.length"
            @click="runIlluminance"
          >
            运行照度模拟
          </el-button>
          <el-switch v-model="overlayIllum" active-text="叠加到画布" @change="onOverlayIllum" />
        </div>

        <div v-if="illumResult" class="ap-summary">
          <div class="ap-stat">房间 {{ illumResult.rooms.length }}</div>
          <div class="ap-stat">平均 {{ fmtLx(illumResult.stats.avgLx) }} lx</div>
          <div class="ap-stat">达标率 {{ pct(illumResult.stats.compliantRatio) }}%</div>
          <div class="ap-stat" :class="{ 'is-bad': !illumResult.stats.pass }">
            {{ illumResult.stats.pass ? '整体达标' : '存在不达标' }}
          </div>
        </div>

        <div v-if="illumResult" class="ap-table">
          <div class="ap-row ap-row-head">
            <span>房间</span><span>标准</span><span>平均</span><span>均匀度</span><span>判定</span>
          </div>
          <div v-for="room in illumResult.rooms" :key="room.roomId" class="ap-row">
            <span :title="room.roomName">{{ room.roomName }}</span>
            <span>{{ room.standardLx }}</span>
            <span>{{ fmtLx(room.avgLx) }}</span>
            <span>{{ (room.u0 * 100).toFixed(0) }}%</span>
            <span>
              <el-tag :type="room.pass ? 'success' : 'danger'" size="small">{{ room.pass ? '达标' : '不达标' }}</el-tag>
            </span>
          </div>
        </div>

        <div v-if="illumResult" class="ap-legend">
          <span v-for="item in illumResult.legend" :key="item.label" class="ap-chip">
            <i :style="{ background: item.color }" />{{ item.label }}
          </span>
        </div>
        <div v-if="illumResult" class="ap-disclaimer">{{ illumResult.disclaimer }}</div>
        <div v-else class="ap-empty">先在图上布置灯具，再运行模拟</div>
      </el-tab-pane>

      <!-- ==================== WiFi 热力图 ==================== -->
      <el-tab-pane label="WiFi 热力图" name="wifi">
        <div class="ap-run">
          <el-button
            type="primary"
            size="small"
            :loading="wifiLoading"
            :disabled="!apItems.length"
            @click="runWifi"
          >
            运行 WiFi 分析
          </el-button>
          <el-switch v-model="overlayWifi" active-text="叠加到画布" @change="onOverlayWifi" />
        </div>

        <div v-if="wifiResult" class="ap-summary">
          <div class="ap-stat">AP {{ apItems.length }}</div>
          <div class="ap-stat">覆盖 {{ pct(wifiResult.stats.coveragePct) }}%</div>
          <div class="ap-stat">最弱 {{ fmtDbm(wifiResult.stats.minDbm) }} dBm</div>
          <div class="ap-stat">推荐 {{ wifiResult.apCountSuggestion.recommended }} 台</div>
        </div>

        <div v-if="wifiResult" class="ap-table">
          <div class="ap-row ap-row-head">
            <span>房间</span><span>平均</span><span>覆盖</span><span>判定</span>
          </div>
          <div v-for="room in wifiResult.rooms" :key="room.roomId" class="ap-row">
            <span :title="room.roomName">{{ room.roomName }}</span>
            <span>{{ fmtDbm(room.avgDbm) }}</span>
            <span>{{ pct(room.coveragePct) }}%</span>
            <span>
              <el-tag :type="room.weak ? 'danger' : 'success'" size="small">{{ room.weak ? '偏弱' : '良好' }}</el-tag>
            </span>
          </div>
        </div>

        <div class="ap-subhead">AP 列表</div>
        <div class="ap-ap-list">
          <div v-for="ap in apItems" :key="String(ap.id)" class="ap-ap">
            <span>{{ ap.productName || ap.name || 'AP' }}</span>
            <span class="ap-ap-meta">{{ apParams(ap).band }}G · {{ apParams(ap).txPowerDbm }} dBm</span>
          </div>
          <div v-if="!apItems.length" class="ap-empty">图上还没有 AP 点位</div>
        </div>
        <el-button size="small" plain @click="emit('add-ap')">在画布上添加 AP</el-button>

        <div v-if="wifiResult" class="ap-legend">
          <span v-for="item in wifiResult.legend" :key="item.label" class="ap-chip">
            <i :style="{ background: item.color }" />{{ item.label }}
          </span>
        </div>
        <div v-if="wifiResult" class="ap-disclaimer">{{ wifiResult.disclaimer }}</div>
      </el-tab-pane>

      <!-- ==================== 自动回路 ==================== -->
      <el-tab-pane label="自动回路" name="circuits">
        <div class="ap-run">
          <el-button type="primary" size="small" :loading="circLoading" @click="runCircuits">
            重新规划回路
          </el-button>
        </div>

        <div v-if="circResult" class="ap-summary">
          <div class="ap-stat">回路 {{ circResult.circuits.length }}</div>
          <div class="ap-stat">总负载 {{ circResult.summary.totalLoadW }} W</div>
          <div class="ap-stat" :class="{ 'is-bad': circResult.summary.overloadedCount > 0 }">
            过载 {{ circResult.summary.overloadedCount }} 路
          </div>
        </div>

        <div v-for="c in circuits" :key="c.id" class="ap-circuit">
          <div class="ap-circuit-head">
            <el-input v-model="c.name" size="small" class="ap-circuit-name" @change="onRename(c)" />
            <el-tag :type="c.overloaded ? 'danger' : 'info'" size="small">{{ c.typeName }}</el-tag>
          </div>
          <div class="ap-circuit-meta">
            <span>断路器</span>
            <el-input-number
              :model-value="c.breakerA"
              :min="6"
              :max="63"
              :step="1"
              size="small"
              controls-position="right"
              class="ap-breaker"
              @change="(v) => onBreaker(c, Number(v))"
            />
            <span>A</span>
            <span class="ap-load">{{ c.loadW }} / {{ c.capacityW }} W</span>
            <span :class="{ 'is-bad': c.overloaded }">{{ c.usagePct }}%</span>
          </div>
          <div class="ap-circuit-rooms">房间：{{ c.roomNames.length ? c.roomNames.join('、') : '—' }}</div>
          <div class="ap-circuit-items">
            <span v-for="id in c.itemIds" :key="id" class="ap-item">
              {{ itemName(id) }}
            </span>
          </div>
          <div class="ap-circuit-actions">
            <el-button link size="small" @click="onSplit(c)">拆分</el-button>
            <el-button link size="small" @click="onMerge(c)">合并</el-button>
            <el-button link size="small" :type="offCircuits.has(c.id) ? 'warning' : 'primary'" @click="toggleCircuit(c)">
              {{ offCircuits.has(c.id) ? '恢复供电' : '模拟断电' }}
            </el-button>
          </div>
          <div v-if="c.issues.length" class="ap-circuit-issues">{{ c.issues.join('；') }}</div>
        </div>

        <div v-if="circResult?.skipped.length" class="ap-skipped">
          <div class="ap-subhead">未纳入回路</div>
          <div v-for="s in circResult.skipped" :key="s.id" class="ap-skipped-item">
            {{ s.productName || s.id }}：{{ s.reason }}
          </div>
        </div>

        <div class="ap-export">
          <el-button size="small" type="primary" plain :loading="reportBusy" data-testid="report-export-pdf" @click="exportPdf">
            导出分析报告 PDF
          </el-button>
          <span v-if="reportStatus" class="ap-report-status" data-testid="report-export-status">{{ reportStatus }}</span>
        </div>
        <div v-if="circResult" class="ap-disclaimer">{{ circResult.disclaimer }}</div>
      </el-tab-pane>
    </el-tabs>
  </aside>
</template>

<script setup lang="ts">
/**
 * v1.0.13 右侧停靠分析面板
 *
 * 三个 tab：照度模拟 / WiFi 热力图 / 自动回路。
 * 计算全部走 analysis/ 内核（Worker 或同步兜底）；面板只做输入组装、结果展示与编辑交互。
 * 回路 / 点位参数等可持久化修改通过 emit 交回 index.vue 统一落盘。
 */
import { computed, onMounted, ref, watch } from 'vue'
import type {
  AnalysisFloorplan,
  AnalysisRoom,
  AnalysisWall,
  Circuit,
  IlluminanceResult,
  WifiResult,
  CircuitPlanResult
} from './analysis/types'
import {
  buildCircuitItems,
  buildIlluminanceInput,
  buildWifiInput,
  isApItem,
  resolveLampParams
} from './analysis/adapters'
import {
  computeCircuits,
  mergeCircuits,
  moveCircuitItem,
  renameCircuit,
  splitCircuit,
  updateCircuitBreaker
} from './analysis/circuits'
import { runIlluminance as runIlluminanceKernel, runWifi as runWifiKernel } from './analysis/client'
import { exportAnalysisReport } from '@/api/saas/plan/designer'
import type { DesignerItem, DesignerRoom, DesignerWall } from '@/api/saas/plan/designer'

const props = defineProps<{
  planId: string
  planName?: string
  activeFloorplanId: any
  floorplan: any
  rooms: DesignerRoom[]
  walls: DesignerWall[]
  items: DesignerItem[]
  analysis?: { circuits?: Record<string, Circuit[]>; dimensions?: Record<string, any[]> } | null
  overlayKind?: 'none' | 'illuminance' | 'wifi'
}>()

const emit = defineEmits<{
  (e: 'overlay-toggle', v: 'none' | 'illuminance' | 'wifi'): void
  (e: 'heatmap', v: { kind: 'illuminance' | 'wifi'; result: any }): void
  (e: 'add-ap'): void
  (e: 'circuits-change', v: Circuit[]): void
  (e: 'disabled-change', v: string[]): void
  (e: 'close'): void
}>()

const message = useMessage()

// ==================== 标签页 / 叠加层 ====================
const tab = ref<'illuminance' | 'wifi' | 'circuits'>('illuminance')
const overlay = ref<'none' | 'illuminance' | 'wifi'>(props.overlayKind || 'none')

const overlayIllum = computed({
  get: () => overlay.value === 'illuminance',
  set: (v: boolean) => onOverlayKind(v ? 'illuminance' : 'none')
})
const overlayWifi = computed({
  get: () => overlay.value === 'wifi',
  set: (v: boolean) => onOverlayKind(v ? 'wifi' : 'none')
})

const onOverlayKind = (kind: 'none' | 'illuminance' | 'wifi') => {
  overlay.value = kind
  emit('overlay-toggle', kind)
  if (kind === 'illuminance' && illumResult.value) {
    emit('heatmap', { kind, result: illumResult.value })
  } else if (kind === 'wifi' && wifiResult.value) {
    emit('heatmap', { kind, result: wifiResult.value })
  }
}
const onOverlayIllum = () => onOverlayKind(overlayIllum.value ? 'illuminance' : 'none')
const onOverlayWifi = () => onOverlayKind(overlayWifi.value ? 'wifi' : 'none')

// ==================== 内核输入组装 ====================
const floorplanAnalysis = computed<AnalysisFloorplan>(() => ({
  id: String(props.floorplan?.id ?? props.activeFloorplanId ?? ''),
  name: props.floorplan?.name,
  scaleRatio: props.floorplan?.scaleRatio,
  imageWidth: props.floorplan?.imageWidth,
  imageHeight: props.floorplan?.imageHeight
}))

const roomsAnalysis = computed<AnalysisRoom[]>(() =>
  props.rooms.map((r) => ({
    id: String(r.id ?? ''),
    name: r.name,
    shapeType: r.shapeType,
    rectX: r.rectX,
    rectY: r.rectY,
    rectW: r.rectW,
    rectH: r.rectH,
    polygon: r.polygon,
    areaSqm: r.areaSqm ?? null,
    roomType: r.roomType ?? null
  }))
)

const wallsAnalysis = computed<AnalysisWall[]>(() =>
  props.walls.map((w) => ({
    id: String(w.id ?? ''),
    x1: Number(w.x1),
    y1: Number(w.y1),
    x2: Number(w.x2),
    y2: Number(w.y2),
    material: w.material,
    wallType: w.wallType,
    heightM: w.heightM ?? null,
    openings: (w.openings || []).map((o) => ({
      openingType: o.openingType,
      offsetRatio: o.offsetRatio,
      widthPx: o.widthPx,
      material: o.material,
      manualState: o.manualState ?? null,
      open: o.open,
      heightM: o.heightM ?? null
    }))
  }))
)

// ==================== 照度 ====================
const illumLoading = ref(false)
const illumResult = ref<IlluminanceResult | null>(null)

const runIlluminance = async () => {
  illumLoading.value = true
  try {
    const input = buildIlluminanceInput(
      floorplanAnalysis.value,
      roomsAnalysis.value,
      wallsAnalysis.value,
      props.items
    )
    illumResult.value = await runIlluminanceKernel(input)
    if (overlay.value === 'illuminance') {
      emit('heatmap', { kind: 'illuminance', result: illumResult.value })
    }
  } catch (err: any) {
    message.error(err?.message || '照度模拟失败')
  } finally {
    illumLoading.value = false
  }
}

// ==================== WiFi ====================
const wifiLoading = ref(false)
const wifiResult = ref<WifiResult | null>(null)

const apItems = computed(() => props.items.filter(isApItem))
const apParams = (item: DesignerItem) => {
  const p = item.params || {}
  return {
    band: p.band === '5' ? '5' : '2.4',
    txPowerDbm: Number(p.txPowerDbm) > 0 ? Number(p.txPowerDbm) : 20,
    channel: p.channel ?? null,
    antennaGainDbi: Number(p.antennaGainDbi) || 0
  }
}

const runWifi = async () => {
  wifiLoading.value = true
  try {
    const input = buildWifiInput(
      floorplanAnalysis.value,
      roomsAnalysis.value,
      wallsAnalysis.value,
      props.items
    )
    wifiResult.value = await runWifiKernel(input)
    if (overlay.value === 'wifi') {
      emit('heatmap', { kind: 'wifi', result: wifiResult.value })
    }
  } catch (err: any) {
    message.error(err?.message || 'WiFi 分析失败')
  } finally {
    wifiLoading.value = false
  }
}

// ==================== 回路 ====================
const circLoading = ref(false)
const circResult = ref<CircuitPlanResult | null>(null)
const circuits = ref<Circuit[]>([])
const offCircuits = ref<Set<string>>(new Set())

const persistedCircuits = computed<Circuit[]>(
  () => props.analysis?.circuits?.[String(props.activeFloorplanId)] || []
)

/** 用持久化桶刷新面板本地回路列表；若已有规划结果同步更新摘要（撤销/重做后保持与画布一致） */
const syncCircuitsFromMeta = (v: Circuit[]) => {
  const list = v || []
  circuits.value = list
  if (circResult.value) {
    const sum = (type: Circuit['type']) =>
      Math.round(list.filter((c) => c.type === type).reduce((a, c) => a + Number(c.loadW || 0), 0) * 10) / 10
    const totalLoadW = Math.round(list.reduce((a, c) => a + Number(c.loadW || 0), 0) * 10) / 10
    circResult.value = {
      ...circResult.value,
      circuits: list,
      summary: {
        totalLoadW,
        lightingLoadW: sum('lighting'),
        socketLoadW: sum('socket'),
        acLoadW: sum('ac'),
        circuitCount: list.length,
        overloadedCount: list.filter((c) => c.overloaded).length
      }
    }
  }
}

onMounted(() => {
  syncCircuitsFromMeta(persistedCircuits.value)
})
watch(persistedCircuits, (v) => {
  // 外部变更（撤销 / 重做 / 加载最新 / 切换楼层）时同步；自身 emit 回来的同一引用不重复处理
  if (v !== circuits.value) {
    syncCircuitsFromMeta(v || [])
  }
})
watch(
  () => props.activeFloorplanId,
  () => {
    circuits.value = persistedCircuits.value
    circResult.value = null
    offCircuits.value = new Set()
    illumResult.value = null
    wifiResult.value = null
  }
)

/** 各点位已知功率 W（拆分 / 合并 / 移动 / 改断路器重算容量用） */
const itemPowerMap = (): Record<string, number> => {
  const map: Record<string, number> = {}
  for (const it of props.items) {
    const lamp = resolveLampParams(it).powerW
    map[String(it.id)] = Number(it.params?.powerW) || lamp || Number(it.powerW) || 0
  }
  return map
}

const persistCircuits = () => emit('circuits-change', circuits.value)

const runCircuits = async () => {
  circLoading.value = true
  try {
    const inputs = buildCircuitItems(props.items, roomsAnalysis.value)
    const result = computeCircuits(inputs)
    circResult.value = result
    circuits.value = result.circuits
    persistCircuits()
  } catch (err: any) {
    message.error(err?.message || '回路规划失败')
  } finally {
    circLoading.value = false
  }
}

const applyCircuits = (next: Circuit[]) => {
  circuits.value = next
  persistCircuits()
}

const onSplit = (c: Circuit) => {
  applyCircuits(splitCircuit(circuits.value, c.id, itemPowerMap()))
}

const onMerge = (target: Circuit) => {
  const other = circuits.value.find((x) => x.type === target.type && x.id !== target.id)
  if (!other) {
    message.warning('没有同类型回路可合并')
    return
  }
  try {
    applyCircuits(mergeCircuits(circuits.value, target.id, other.id, itemPowerMap()))
  } catch (err: any) {
    message.error(err?.message || '合并失败')
  }
}

const onRename = (c: Circuit) => {
  if (!c.name.trim()) return
  applyCircuits(renameCircuit(circuits.value, c.id, c.name.trim()))
}

const onBreaker = (c: Circuit, breakerA: number) => {
  try {
    applyCircuits(updateCircuitBreaker(circuits.value, c.id, breakerA, itemPowerMap()))
  } catch (err: any) {
    message.error(err?.message || err)
  }
}

const toggleCircuit = (c: Circuit) => {
  const next = new Set(offCircuits.value)
  if (next.has(c.id)) next.delete(c.id)
  else next.add(c.id)
  offCircuits.value = next
  const disabled = [...next].flatMap((id) => circuits.value.find((x) => x.id === id)?.itemIds || [])
  emit('disabled-change', disabled)
}

const itemName = (id: string) => {
  const it = props.items.find((x) => String(x.id) === String(id))
  return it?.productName || it?.name || id
}

// ==================== 导出 PDF ====================
const reportBusy = ref(false)
const reportStatus = ref('')

const buildIlluminanceReport = (r: IlluminanceResult) => {
  const s = r.stats
  return {
    areaSqm: s.areaSqm,
    avgLx: s.avgLx,
    minLx: s.minLx,
    maxLx: s.maxLx,
    u0: s.u0,
    lpd: s.lpd,
    totalLoadW: s.totalLoadW,
    standardLx: s.standardLx,
    standardU0: s.standardU0,
    lpdLimit: s.lpdLimit,
    compliantRatio: s.compliantRatio,
    pass: s.pass,
    thresholdNote: r.thresholdNote,
    rooms: r.rooms.map((x) => ({
      roomName: x.roomName,
      roomTypeName: x.roomTypeName,
      areaSqm: x.areaSqm,
      avgLx: x.avgLx,
      minLx: x.minLx,
      maxLx: x.maxLx,
      u0: x.u0,
      lpd: x.lpd,
      standardLx: x.standardLx,
      standardU0: x.standardU0,
      lpdLimit: x.lpdLimit,
      loadW: x.loadW,
      pass: x.pass,
      issues: x.issues
    }))
  }
}

const buildWifiReport = (r: WifiResult) => {
  const s = r.stats
  return {
    areaSqm: s.areaSqm,
    avgDbm: s.avgDbm,
    minDbm: s.minDbm,
    maxDbm: s.maxDbm,
    coveragePct: s.coveragePct,
    goodPct: s.goodPct,
    thresholdDbm: s.thresholdDbm,
    weakAreaSqm: s.weakAreaSqm,
    currentApCount: apItems.value.length,
    recommendedApCount: r.apCountSuggestion.recommended,
    apSuggestionReason: r.apCountSuggestion.reason,
    aps: apItems.value.map((ap) => {
      const p = apParams(ap)
      const advice = r.channelPlan.find((a) => String(a.apId) === String(ap.id))
      return {
        name: ap.productName || ap.name || 'AP',
        band: p.band,
        channel: p.channel,
        recommendedChannel: advice?.recommendedChannel ?? null,
        txPowerDbm: p.txPowerDbm
      }
    }),
    rooms: r.rooms.map((x) => ({
      roomName: x.roomName,
      areaSqm: x.areaSqm,
      avgDbm: x.avgDbm,
      minDbm: x.minDbm,
      coveragePct: x.coveragePct,
      weak: x.weak
    })),
    channelLines: r.channelPlan.map(
      (c) =>
        `${c.name || c.apId} ${c.band}G：当前 ${c.currentChannel ?? '自动'} → 建议 ${c.recommendedChannel}${
          c.conflict ? '（存在同频冲突）' : ''
        }`
    ),
    weakRooms: r.weakRooms.map(
      (w) => `${w.roomName}：平均 ${Number(w.avgDbm).toFixed(1)} dBm，覆盖率 ${(Number(w.coveragePct) * 100).toFixed(1)}%`
    )
  }
}

const buildCircuitsReport = (list: Circuit[], result: CircuitPlanResult | null) => {
  if (!list.length && !result) return null
  const sum = (type: Circuit['type']) =>
    Math.round(list.filter((c) => c.type === type).reduce((a, c) => a + Number(c.loadW || 0), 0) * 10) / 10
  const totalLoadW = result ? result.summary.totalLoadW : Math.round(list.reduce((a, c) => a + Number(c.loadW || 0), 0) * 10) / 10
  return {
    totalLoadW,
    lightingLoadW: result ? result.summary.lightingLoadW : sum('lighting'),
    socketLoadW: result ? result.summary.socketLoadW : sum('socket'),
    acLoadW: result ? result.summary.acLoadW : sum('ac'),
    circuitCount: result ? result.summary.circuitCount : list.length,
    overloadedCount: result ? result.summary.overloadedCount : list.filter((c) => c.overloaded).length,
    derate: result ? result.derate : 0.8,
    rows: list.map((c) => ({
      code: c.code,
      name: c.name,
      typeName: c.typeName,
      breakerA: c.breakerA,
      pointCount: c.itemIds.length,
      loadW: c.loadW,
      capacityW: c.capacityW,
      usagePct: c.usagePct,
      overloaded: c.overloaded,
      issues: c.issues
    })),
    skipped: (result?.skipped || []).map((s) => `${s.productName || s.id}：${s.reason}`)
  }
}

const exportPdf = async () => {
  reportBusy.value = true
  reportStatus.value = '正在生成…'
  try {
    // 报告接口使用扁平化 VO（与内核结构不同），在此做一次映射，未运行的段传 null
    const blob = await exportAnalysisReport({
      planId: props.planId,
      planName: props.planName,
      floorplanName: props.floorplan?.name,
      generatedAt: new Date().toISOString(),
      illuminance: illumResult.value ? buildIlluminanceReport(illumResult.value) : null,
      wifi: wifiResult.value ? buildWifiReport(wifiResult.value) : null,
      circuits: buildCircuitsReport(circuits.value, circResult.value)
    })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `方案专业分析报告-${props.floorplan?.name || '平面图'}-${new Date().toISOString().slice(0, 10)}.pdf`
    a.style.display = 'none'
    document.body.appendChild(a)
    a.click()
    a.remove()
    // 立即 revoke 会让 Chrome 取消尚未开始的 blob 下载；延后释放
    window.setTimeout(() => URL.revokeObjectURL(url), 1500)
    reportStatus.value = '报告已导出'
  } catch (err: any) {
    reportStatus.value = err?.message || '导出失败'
  } finally {
    reportBusy.value = false
  }
}

// ==================== 展示格式化 ====================
const fmtLx = (v: number) => Number(v).toFixed(0)
const fmtDbm = (v: number) => Number(v).toFixed(0)
const pct = (v: number) => (Number(v) * 100).toFixed(1)
</script>

<style lang="scss" scoped>
.analysis-panel {
  width: 340px;
  height: 100%;
  display: flex;
  flex-direction: column;
  border-left: 1px solid var(--border-color, var(--color-palette-e5e7eb));
  background: var(--bg-color, var(--color-palette-ffffff));
  overflow: hidden;
}

.ap-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-bottom: 1px solid var(--border-color, var(--color-palette-e5e7eb));
}

.ap-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.ap-tabs {
  flex: 1;
  overflow-y: auto;
  padding: 0 12px;
}

.ap-run {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin: 8px 0;
}

.ap-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 8px 0;
}

.ap-stat {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  background: var(--bg-color-secondary, var(--color-palette-f5f6fa));
  border-radius: 6px;
  padding: 4px 8px;

  &.is-bad {
    color: var(--color-palette-dc2626);
  }
}

.ap-table {
  margin: 8px 0;
}

.ap-row {
  display: grid;
  grid-template-columns: 1.4fr 0.8fr 0.8fr 0.8fr 0.8fr;
  gap: 4px;
  font-size: 12px;
  color: var(--text-primary, var(--color-palette-1c1b2e));
  padding: 4px 0;

  &.ap-row-head {
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    font-size: 11px;
  }

  span:first-child {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.ap-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 8px 0;
}

.ap-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  i {
    width: 12px;
    height: 12px;
    border-radius: 3px;
    display: inline-block;
  }
}

.ap-disclaimer {
  margin: 8px 0;
  font-size: 11px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.ap-empty {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  padding: 12px 0;
}

.ap-subhead {
  font-size: 12px;
  font-weight: 600;
  margin: 10px 0 6px;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.ap-ap-list {
  margin-bottom: 8px;
}

.ap-ap {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  padding: 3px 0;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.ap-ap-meta {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.ap-circuit {
  border: 1px solid var(--border-color, var(--color-palette-e5e7eb));
  border-radius: 8px;
  padding: 8px;
  margin-bottom: 8px;
}

.ap-circuit-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.ap-circuit-name {
  flex: 1;
}

.ap-circuit-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.ap-breaker {
  width: 88px;
}

.ap-load {
  margin-left: auto;
}

.ap-circuit-rooms {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin: 4px 0;
}

.ap-circuit-items {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.ap-item {
  font-size: 11px;
  background: var(--bg-color-secondary, var(--color-palette-f5f6fa));
  border-radius: 4px;
  padding: 2px 6px;
}

.ap-circuit-actions {
  display: flex;
  gap: 4px;
  margin-top: 6px;
}

.ap-circuit-issues {
  margin-top: 4px;
  font-size: 11px;
  color: var(--color-palette-dc2626);
}

.ap-skipped {
  margin: 8px 0;
}

.ap-skipped-item {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  padding: 2px 0;
}

.ap-export {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 10px 0;
}

.ap-report-status {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
