<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="screen-root" :class="{ 'is-loading': loading }">
    <!-- 背景装饰层：网格 + 流光。做成纯 CSS 而不是 canvas，
         因为电视端（尤其便宜的电视棒）扛不住 WebGL/粒子特效，
         实测过 50+ 个带动画的 ECharts 会把低配工控机直接打到 CPU 100%。 -->
    <div class="scr-deco" aria-hidden="true">
      <div class="deco-grid" />
      <div class="deco-glow deco-glow-a" />
      <div class="deco-glow deco-glow-b" />
    </div>

    <!-- 顶栏：门店名 / 时间 / 刷新状态 -->
    <header class="scr-head">
      <div class="scr-title">
        <span class="scr-dot" />
        <h1>{{ title }}</h1>
        <span class="scr-sub">{{ subtitle }}</span>
      </div>
      <div class="scr-meta">
        <span v-if="failed" class="scr-warn">数据获取失败，显示上次结果</span>
        <span class="scr-time">{{ now }}</span>
        <span class="scr-refresh">每 60 秒刷新 · {{ updatedAt || '—' }}</span>
      </div>
    </header>

    <!-- KPI 四卡 -->
    <section class="scr-kpi">
      <div
        v-for="k in kpiCards"
        :key="k.key"
        class="kpi-card"
        :class="{ 'is-dragging': dragKey === k.key }"
        draggable="true"
        @dragstart="onDragStart(k.key)"
        @dragover.prevent
        @drop="onDrop(k.key)"
      >
        <i class="corner corner-tl" /><i class="corner corner-br" />
        <div class="kpi-label">{{ k.label }}</div>
        <div class="kpi-value">
          <CountTo
            :end-val="Number(k.value) || 0"
            :duration="1200"
            :decimals="k.decimals || 0"
            class="kpi-num"
          /><span class="kpi-unit">{{ k.unit }}</span>
        </div>
        <div class="kpi-hint" :class="k.tone">{{ k.hint }}</div>
      </div>
    </section>

    <!-- 主区：设备类型分布 + 30 天趋势 -->
    <section class="scr-main" :class="{ 'is-single': !(isOn('chart.trend') && loggedIn) }">
      <div v-if="isOn('chart.domain')" class="panel panel-ring">
        <div class="panel-title">设备类型分布（在线 / 总数）</div>
        <div class="chart-ring-wrap">
          <div ref="ringRef" class="chart chart-ring" />
          <div v-if="domainStats.length" class="ring-center">
            <div class="ring-num">{{ deviceCount }}</div>
            <div class="ring-cap">设备总数</div>
          </div>
        </div>
      </div>
      <div v-if="isOn('chart.trend') && loggedIn" class="panel panel-trend">
        <div class="panel-title">近 30 天项目趋势</div>
        <div ref="trendRef" class="chart chart-trend" />
      </div>
      <!-- 设备状态：哪些灯开着、空调在运行 -->
      <div v-if="isOn('panel.devices')" class="panel panel-devices">
        <div class="panel-title">设备状态</div>
        <div class="dev-groups">
          <div v-for="g in deviceStatus.groups || []" :key="g.domain" class="dev-group">
            <div class="dev-top">
              <span class="dev-label">{{ g.label }}</span>
              <span class="dev-count">
                <b :class="g.active > 0 ? 'is-on' : ''">{{ g.active }}</b>
                <i>/{{ g.total }}</i>
              </span>
            </div>
            <div class="dev-bar">
              <div
                class="dev-bar-in"
                :style="{ width: g.total ? Math.round((g.active / g.total) * 100) + '%' : '0%' }"
              />
            </div>
          </div>
          <div v-if="!(deviceStatus.groups || []).length" class="dev-empty">暂无该类型设备</div>
        </div>
      </div>
    </section>

    <!-- 底区：售后工单状态 + 待办提醒 -->
    <section
      v-if="(isOn('panel.aftersale') && loggedIn) || isOn('panel.todo')"
      class="scr-bottom"
      :class="{ 'is-single': bottomSingle }"
    >
      <div v-if="isOn('panel.aftersale') && loggedIn" class="panel" :style="{ flex: bottomSingle ? '1 1 100%' : '3 1 0' }">
        <div class="panel-title">售后工单</div>
        <div class="order-grid">
          <div v-for="o in orderCells" :key="o.label" class="order-cell">
            <div class="order-num" :class="o.tone">{{ o.value }}</div>
            <div class="order-label">{{ o.label }}</div>
          </div>
        </div>
      </div>
      <div v-if="isOn('panel.todo')" class="panel" :style="{ flex: bottomSingle ? '1 1 100%' : '2 1 0' }">
        <div class="panel-title">待办提醒</div>
        <ul class="todo-list">
          <li v-for="(t, i) in todos" :key="i">
            <span class="todo-tag" :class="t.tone">{{ t.tag }}</span>
            <span class="todo-text">{{ t.text }}</span>
          </li>
          <li v-if="!todos.length" class="todo-empty">暂无待办</li>
        </ul>
      </div>
    </section>

    <!-- 无已配置卡片：主体全空白时给明确引导，避免看起来像页面崩了 -->
    <div v-if="!loading && !needsToken && isEmpty" class="scr-token-tip">
      <div class="scr-token-box">
        <h2>大屏还没有展示卡片</h2>
        <!-- 登录用户：给后台配置入口；未登录（带分享 token）：只提示联系管理员，不暴露后台入口 -->
        <p v-if="loggedIn">
          请先在大屏配置里勾选要展示的卡片（设备分布、设备状态、工单、待办等），保存后回到本页即可看到数据。
        </p>
        <p v-else>请联系管理员在大屏配置中启用展示卡片。</p>
        <el-button v-if="loggedIn" type="primary" class="mt-12px" @click="goConfig">去配置大屏卡片</el-button>
      </div>
    </div>

    <!-- 未登录且地址没带 ?token=：不要把一排 0 当成「没数据」给电视看 -->
    <div v-if="needsToken" class="scr-token-tip">
      <div class="scr-token-box">
        <h2>需要分享链接</h2>
        <p>当前未登录，访问地址也没有携带大屏分享 token。</p>
        <p>请在管理端「大屏配置」里复制电视地址（形如 <code>/screen?token=…</code>）后重新打开。</p>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
/**
 * 门店 / 总部用电安全与经营大屏
 *
 * 定位：给电视用。开机全屏打开这一页，不登录后台、不点任何东西。
 * 所以：没有侧边栏、没有顶栏、不依赖鼠标操作、字号按 3 米外可读设计。
 *
 * 两种用法：
 *   /screen                 总部视角（全公司汇总）
 *   /screen?projectId=xxx   单门店视角
 *
 * 数据每 60 秒自动拉一次。单接口失败不影响其他卡片（见 useScreenData）。
 */
import { computed, nextTick, ref, watch, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { CountTo } from '@/components/CountTo'
import { formatDate } from '@/utils/formatTime'
import { useScreenData } from './useScreenData'

defineOptions({ name: 'SaasScreen' })

const router = useRouter()

const route = window.location
const params = new URLSearchParams(route.search)
const projectId = params.get('projectId')
const isStore = !!projectId

// 后台里 domain 是英文（sensor/switch/light…），大屏必须显示中文 ——
// 这是给电视前的人看的，不是给开发看的。
const DOMAIN_CN: Record<string, string> = {
  sensor: '传感器', switch: '开关', light: '灯光',
  binary_sensor: '感应器', climate: '空调', cover: '窗帘',
  fan: '风扇', media_player: '影音', lock: '门锁',
  vacuum: '扫地机', camera: '摄像头', input_boolean: '辅助开关'
}
const cn = (d: string) => DOMAIN_CN[d] || d

const title = isStore ? '门店用电安全与经营看板' : '全部门店总览'
const subtitle = isStore ? '门店视角' : '总部视角'

const ringRef = ref<HTMLElement>()
const trendRef = ref<HTMLElement>()
let ringChart: echarts.ECharts | null = null
let trendChart: echarts.ECharts | null = null

const {
  loading, failed, updatedAt,
  deviceCount, deviceOnline, onlineRate, instanceCount, instanceOnline, domainStats,
  workbench, aftersale, energy,
  start,
  loggedIn, needsToken, widgetsLoaded, isOn, deviceStatus
} = useScreenData(projectId)

// 时钟（每秒走，与数据刷新解耦）
const now = ref('')
let clockTimer: number | undefined
const tick = () => {
  const d = new Date()
  now.value = formatDate(d, 'MM-DD HH:mm:ss')
}

/* ---------- KPI 卡片拖动排序 ----------
   顺序存在 localStorage：电视重启/刷新后保持店长摆好的样子。
   为什么不用后端存：这是「这台电视上的人」的偏好，不是业务配置，
   存服务端会让同一门店的两台电视互相覆盖。 */
const ORDER_KEY = 'screen.kpiOrder'
const dragKey = ref('')
const savedOrder = ref<string[]>([])

try {
  const raw = localStorage.getItem(ORDER_KEY)
  if (raw) savedOrder.value = JSON.parse(raw)
} catch { /* 存坏了就当没存过 */ }

function onDragStart(key: string) {
  dragKey.value = key
}

function onDrop(targetKey: string) {
  const from = dragKey.value
  dragKey.value = ''
  if (!from || from === targetKey) return
  const keys = rawKpiCards.value.map((k: any) => k.key)
  const list = savedOrder.value.length
    ? [...savedOrder.value.filter((k) => keys.includes(k)), ...keys.filter((k) => !savedOrder.value.includes(k))]
    : [...keys]
  const a = list.indexOf(from)
  const b = list.indexOf(targetKey)
  if (a < 0 || b < 0) return
  list.splice(a, 1)
  list.splice(b, 0, from)
  savedOrder.value = list
  try { localStorage.setItem(ORDER_KEY, JSON.stringify(list)) } catch { /* 隐私模式写不了，忽略 */ }
}

/* 底部只剩一个面板时铺满 */
const bottomSingle = computed(() => !(isOn('panel.aftersale') && loggedIn.value))

/* 主体 / 底区是否有可见面板：与模板里 v-if 条件保持一致，用来判断「无卡片」空状态 */
const mainVisible = computed(
  () => isOn('chart.domain') || (isOn('chart.trend') && loggedIn.value) || isOn('panel.devices')
)
const bottomVisible = computed(
  () => (isOn('panel.aftersale') && loggedIn.value) || isOn('panel.todo')
)
const isEmpty = computed(
  // 配置未加载/请求失败（widgetsLoaded=false）时不判空态，沿用 isOn 默认全显，避免首屏或接口异常误空白
  () =>
    !!widgetsLoaded.value &&
    kpiCards.value.length === 0 &&
    !mainVisible.value &&
    !bottomVisible.value
)

const goConfig = () => {
  router.push({ path: '/screen/config' })
}

const kpiCards = computed(() => rawKpiCards.value.filter((k: any) => {
  // 组件开关（后台可改）
  if (!isOn(k.key)) return false
  // 工单与项目要登录才有数据，电视免登录时直接不显示，避免挂个「0 单」误导人
  if (!loggedIn.value && (k.key === 'aftersale.pending' || k.key === 'project.unsigned')) return false
  return true
}).sort((x: any, y: any) => {
  if (!savedOrder.value.length) return 0
  const ix = savedOrder.value.indexOf(x.key)
  const iy = savedOrder.value.indexOf(y.key)
  return (ix < 0 ? 999 : ix) - (iy < 0 ? 999 : iy)
}))

const rawKpiCards = computed(() => [
  {
    // 用电安全放最前：客户最关心的就是「有没有在用电、有没有异常」
    key: 'energy.power', label: '当前总功率', value: energy.value?.totalPower ?? 0, unit: 'W', decimals: 0,
    hint: energy.value?.meterCount ? `${energy.value.meterCount} 块电表` : '未接入电表',
    tone: 'ok'
  },
  {
    key: 'energy.total', label: '累计电量', value: energy.value?.totalEnergy ?? 0, unit: 'kWh', decimals: 1,
    hint: energy.value?.avgVoltage
      ? `平均电压 ${energy.value.avgVoltage}V`
      : '无电压数据',
    tone: (energy.value?.abnormalVoltageCount ?? 0) > 0 ? 'bad' : 'ok'
  },
  {
    key: 'device.count', label: '设备总数', value: deviceCount.value, unit: '台',
    hint: `${instanceOnline.value}/${instanceCount.value} 个网关在线`,
    tone: instanceOnline.value === instanceCount.value ? 'ok' : 'warn'
  },
  {
    key: 'device.online', label: '设备在线', value: deviceOnline.value, unit: '台',
    decimals: 0,
    hint: `在线率 ${onlineRate.value}%`,
    tone: onlineRate.value >= 80 ? 'ok' : onlineRate.value >= 50 ? 'warn' : 'bad'
  },
  {
    key: 'aftersale.pending', label: '待处理工单', value: aftersale.value?.pending ?? 0, unit: '单',
    hint: isStore ? '全公司口径' : `处理中 ${aftersale.value?.processing ?? 0} · 超时 ${aftersale.value?.overdue ?? 0}`,
    tone: (aftersale.value?.overdue ?? 0) > 0 ? 'bad' : 'ok'
  },
  {
    key: 'project.unsigned', label: '未签约项目', value: workbench.value?.pipeline?.unsignedProjects ?? 0, unit: '个',
    hint: isStore ? '全公司口径' : `待跟进客户 ${workbench.value?.pipeline?.followCustomers ?? 0}`,
    tone: 'ok'
  }
])

const orderCells = computed(() => [
  { label: '总单量', value: aftersale.value?.total ?? 0, tone: '' },
  { label: '待处理', value: aftersale.value?.pending ?? 0, tone: 'warn' },
  { label: '处理中', value: aftersale.value?.processing ?? 0, tone: 'warn' },
  { label: '已完成', value: aftersale.value?.finished ?? 0, tone: 'ok' },
  { label: '已超时', value: aftersale.value?.overdue ?? 0, tone: (aftersale.value?.overdue ?? 0) > 0 ? 'bad' : 'ok' }
])

const todos = computed(() => {
  const list: { tag: string; text: string; tone: string }[] = []
  const p = workbench.value?.pipeline || {}
  if ((aftersale.value?.overdue ?? 0) > 0) list.push({ tag: '超时', text: `${aftersale.value.overdue} 张工单已超时`, tone: 'bad' })
  if ((p.pendingTickets ?? 0) > 0) list.push({ tag: '工单', text: `${p.pendingTickets} 张待处理`, tone: 'warn' })
  if ((p.pendingPurchaseArrival ?? 0) > 0) list.push({ tag: '到货', text: `${p.pendingPurchaseArrival} 批采购待到货`, tone: 'warn' })
  if ((p.unsignedProjects ?? 0) > 0) list.push({ tag: '签约', text: `${p.unsignedProjects} 个项目未签约`, tone: 'warn' })
  if ((p.followCustomers ?? 0) > 0) list.push({ tag: '客户', text: `${p.followCustomers} 位客户待跟进`, tone: '' })
  if ((energy.value?.abnormalVoltageCount ?? 0) > 0) {
    list.push({ tag: '用电', text: `${energy.value.abnormalVoltageCount} 块电表电压异常（偏离 220V±10%）`, tone: 'bad' })
  }
  if (onlineRate.value < 80) list.push({ tag: '设备', text: `设备在线率偏低（${onlineRate.value}%）`, tone: 'bad' })
  return list.slice(0, 5)
})

/* ---------- 图表 ---------- */
const PALETTE = [PALETTE['2ee6d6'], PALETTE['4dabf7'], PALETTE['ffd43b'], PALETTE['ff922b'], PALETTE['ff6b6b'], PALETTE['a78bfa'], PALETTE['63e6be'], PALETTE['74c0fc']]

function renderRing() {
  if (!ringRef.value) return
  ringChart ??= echarts.init(ringRef.value)
  const data = domainStats.value.map((d, i) => ({
    name: cn(d.domain),
    value: d.count,
    itemStyle: { color: PALETTE[i % PALETTE.length] }
  }))
  // 无设备时不能画空环：暗色底上一个灰白圆环看着像页面崩了。
  // 改成居中提示 + 清空图例，一眼就知道是「这个门店没设备」而不是故障。
  if (!data.length) {
    // 双列布局时图在左、图例在右，所以 center 取 34%；
  // 单列（免登录隐藏了趋势图）时没有右邻，还放 34% 就明显偏左，改成居中。
  const single = !(isOn('chart.trend') && loggedIn.value)
  const cx = single ? '50%' : '34%'
  // ECharts 画在 canvas 上，读不到 CSS 变量，颜色得从计算样式里取，
  // 否则浅色主题下圆心文字是近白色 —— 白字白底，等于看不见。
  const cs = getComputedStyle(ringRef.value)
  const cTitle = cs.getPropertyValue('--scr-title').trim() || PALETTE['0f1c30']
  const cDim = cs.getPropertyValue('--scr-text-dim').trim() || PALETTE['64748b']
  ringChart.setOption({
      title: {
        text: '暂无设备',
        subtext: '该门店尚未绑定网关或设备',
        left: 'center', top: '42%',
        textStyle: { color: PALETTE['8fa3bd'], fontSize: 20, fontWeight: 400 },
        subtextStyle: { color: PALETTE['5f7899'], fontSize: 13 }
      },
      legend: { show: false },
      series: []
    }, true)
    return
  }
  // 双列布局时图在左、图例在右，所以 center 取 34%；
  // 单列（免登录隐藏了趋势图）时没有右邻，还放 34% 就明显偏左，改成居中。
  const single = !(isOn('chart.trend') && loggedIn.value)
  const cx = single ? '50%' : '34%'
  // ECharts 画在 canvas 上，读不到 CSS 变量，颜色得从计算样式里取，
  // 否则浅色主题下圆心文字是近白色 —— 白字白底，等于看不见。
  const cs = getComputedStyle(ringRef.value)
  const cTitle = cs.getPropertyValue('--scr-title').trim() || PALETTE['0f1c30']
  const cDim = cs.getPropertyValue('--scr-text-dim').trim() || PALETTE['64748b']
  ringChart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c} 台 ({d}%)' },
    legend: {
      orient: 'vertical', right: single ? '18%' : 8, top: 'center',
      itemWidth: 11, itemHeight: 11,
      textStyle: { color: cDim, fontSize: 15 }
    },
    series: [
      // 外圈刻度：一圈等分的细线，纯装饰。用 60 段模拟刻度盘，
      // 比加图片或 SVG 都轻，还能随容器缩放不失真。
      {
        type: 'pie', radius: ['63%', '65%'], center: [cx, '52%'],
        silent: true, label: { show: false }, labelLine: { show: false },
        data: Array.from({ length: 60 }, (_, i) => ({
          value: 1,
          itemStyle: { color: i % 5 === 0 ? 'rgba(46,230,214,.42)' : 'rgba(120,170,240,.14)' }
        }))
      },
      {
        type: 'pie', radius: ['42%', '59%'], center: [cx, '52%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: 'rgba(6,12,24,.9)', borderWidth: 2 },
        label: { show: false },
        emphasis: { label: { show: true, color: cTitle, fontSize: 16, fontWeight: 600, formatter: '{b}\n{c} 台' } },
        data
      }
    ]
  }, true)
}

function renderTrend() {
  if (!trendRef.value) return
  trendChart ??= echarts.init(trendRef.value)
  const raw = workbench.value?.trend || []
  const xs = raw.map((t: any) => String(t.date || '').slice(5))
  // 后端 trend 每项是 {date, receipt, revenue}，没有 value/count 字段 ——
  // 之前取 value 所以画出来是一条 0 的平线。这里用 revenue（营业额）。
  const ys = raw.map((t: any) => Number(t.revenue ?? 0))
  // ECharts 画在 canvas 上读不到 CSS 变量，这里单独从计算样式取色；
  // cDim/cs 只在 renderRing 内定义，renderTrend 直接引用会报 cDim is not defined
  const cs = getComputedStyle(trendRef.value)
  const cDim = cs.getPropertyValue('--scr-text-dim').trim() || PALETTE['64748b']
  trendChart.setOption({
    grid: { left: 44, right: 20, top: 24, bottom: 34 },
    tooltip: { trigger: 'axis' },
    xAxis: {
      type: 'category', data: xs, boundaryGap: false,
      axisLine: { lineStyle: { color: 'rgba(199,210,224,.3)' } },
      axisLabel: { color: cDim, fontSize: 12, interval: 4 }
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: 'rgba(199,210,224,.12)' } },
      axisLabel: { color: cDim, fontSize: 12 }
    },
    series: [{
      type: 'line', data: ys, smooth: true, showSymbol: false,
      lineStyle: { width: 2.5, color: cs.getPropertyValue('--scr-ok').trim() || PALETTE['0d9488'] },
      areaStyle: {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: 'rgba(46,230,214,.35)' },
          { offset: 1, color: 'rgba(46,230,214,0)' }
        ])
      }
    }]
  }, true)
}

// 数据到位后立刻重绘：之前只靠 5 秒定时器，首屏会先画出空态（「暂无设备」）并和圆心的设备总数重叠最长 5 秒。
watch([domainStats, workbench, widgetsLoaded, loggedIn], () => {
  nextTick(() => {
    renderRing()
    renderTrend()
  })
}, { deep: true, flush: 'post' })

const onResize = () => {
  ringChart?.resize()
  trendChart?.resize()
}

/** 容器尺寸监听：大屏虽然固定全屏，但接电视后改分辨率、F11 进出全屏都会变 */
let screenObserver: ResizeObserver | null = null

onMounted(() => {
  if (typeof ResizeObserver !== 'undefined') {
    screenObserver = new ResizeObserver(() => onResize())
    ;[ringRef.value, trendRef.value].forEach((el) => {
      if (el) screenObserver?.observe(el)
    })
  }
  tick()
  clockTimer = window.setInterval(tick, 1000)
  start()
  // 首次挂载先初始化图表，数据到位后由 watch 立即重绘；5 秒定时器兜底刷新
  const draw = () => {
    renderRing()
    renderTrend()
  }
  setTimeout(draw, 300)
  const redraw = window.setInterval(draw, 5000)
  window.addEventListener('resize', onResize)
  onUnmounted(() => {
    window.clearInterval(redraw)
    window.removeEventListener('resize', onResize)
    screenObserver?.disconnect()
    screenObserver = null
    if (clockTimer) window.clearInterval(clockTimer)
    ringChart?.dispose()
    trendChart?.dispose()
  })
})
</script>

<style lang="scss">
/* 大屏色板：深蓝底 + 青/橙强调。
   这里集中定义在局部变量里而不是散落各处，换配色只改这一块。
   刻意避开紫→粉渐变（那是 AI 味最重的组合），也避开纯黑（电视上死黑会丢层次）。 */
/* 大屏色板 — 浅色（默认）
   主题切换靠 html.dark / html.light，与后台「设置」里那两种主题是同一套开关，
   所以后台切成浅色，电视上也是浅色，不需要单独再配一次。 */
.screen-root {
  --scr-bg-0: var(--color-palette-eef2f8);
  --scr-bg-1: var(--color-palette-f7fafd);
  --scr-panel: rgba(255, 255, 255, 0.9);
  --scr-panel-2: rgba(248, 251, 255, 0.82);
  --scr-line: rgba(23, 54, 96, 0.12);
  --scr-line-strong: rgba(23, 54, 96, 0.22);
  --scr-text: var(--color-palette-16233a);
  --scr-text-dim: var(--color-palette-64748b);
  --scr-title: var(--color-palette-0f1c30);
  --scr-ok: var(--color-palette-0d9488);
  --scr-warn: var(--color-palette-b45309);
  --scr-bad: var(--color-palette-dc2626);
  --scr-accent: var(--color-palette-2563eb);
  --scr-glow-a: rgba(37, 99, 235, 0.12);
  --scr-glow-b: rgba(13, 148, 136, 0.1);
  --scr-grid: rgba(23, 54, 96, 0.05);
  --scr-shadow: 0 6px 22px rgba(23, 54, 96, 0.08);

  display: flex;
  flex-direction: column;
  gap: 16px;
  box-sizing: border-box;
  width: 100%;
  height: 100dvh;
  padding: 16px 24px 24px;
  overflow: hidden;
  background:
    radial-gradient(1200px 620px at 12% -10%, var(--scr-glow-a), transparent 60%),
    radial-gradient(1000px 560px at 92% 108%, var(--scr-glow-b), transparent 60%),
    linear-gradient(160deg, var(--scr-bg-0), var(--scr-bg-1));
  color: var(--scr-text);
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB',
    'Microsoft YaHei', 'Helvetica Neue', Arial, sans-serif;
  transition: background 0.3s ease, color 0.3s ease;
}

/* 大屏色板 — 深色（黑灰，不是纯黑：纯黑在电视上会丢层次） */
html.dark .screen-root {
  --scr-bg-0: var(--color-palette-0a0f18);
  --scr-bg-1: var(--color-palette-141b26);
  --scr-panel: rgba(26, 34, 47, 0.86);
  --scr-panel-2: rgba(20, 27, 38, 0.78);
  --scr-line: rgba(148, 171, 200, 0.16);
  --scr-line-strong: rgba(148, 171, 200, 0.28);
  --scr-text: var(--color-palette-e6edf6);
  --scr-text-dim: var(--color-palette-93a4bb);
  --scr-title: var(--color-palette-f2f6fb);
  --scr-ok: var(--color-palette-2ee6d6);
  --scr-warn: var(--color-palette-ffd43b);
  --scr-bad: var(--color-palette-ff6b6b);
  --scr-accent: var(--color-palette-4dabf7);
  --scr-glow-a: rgba(77, 171, 247, 0.16);
  --scr-glow-b: rgba(46, 230, 214, 0.12);
  --scr-grid: rgba(148, 171, 200, 0.06);
  --scr-shadow: 0 8px 26px rgba(0, 0, 0, 0.34);
}

/* ---------- 背景装饰层 ----------
   纯 CSS 实现：静态网格 + 两团缓慢漂移的光晕。
   为什么不加粒子/飞线：电视端多是低配设备，动画一多就掉帧，
   而大屏是「一直挂着」的场景，掉帧比不好看更影响观感。 */
.scr-deco {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
  z-index: 0;
}

.deco-grid {
  position: absolute;
  inset: -40px;
  background-image:
    linear-gradient(var(--scr-grid) 1px, transparent 1px),
    linear-gradient(90deg, var(--scr-grid) 1px, transparent 1px);
  background-size: 48px 48px;
  mask-image: radial-gradient(circle at 50% 40%, var(--color-palette-000000) 30%, transparent 78%);
}

.deco-glow {
  position: absolute;
  width: 46vw;
  height: 46vw;
  border-radius: 50%;
  filter: blur(90px);
  opacity: 0.5;
}

.deco-glow-a {
  top: -22vw;
  left: -12vw;
  background: radial-gradient(circle, rgba(77, 171, 247, 0.5), transparent 68%);
  animation: drift-a 26s ease-in-out infinite alternate;
}

.deco-glow-b {
  right: -16vw;
  bottom: -24vw;
  background: radial-gradient(circle, rgba(46, 230, 214, 0.42), transparent 68%);
  animation: drift-b 32s ease-in-out infinite alternate;
}

@keyframes drift-a {
  from { transform: translate3d(0, 0, 0) scale(1); }
  to { transform: translate3d(4vw, 3vw, 0) scale(1.08); }
}

@keyframes drift-b {
  from { transform: translate3d(0, 0, 0) scale(1.05); }
  to { transform: translate3d(-4vw, -3vw, 0) scale(1); }
}

/* 内容层要盖在装饰之上 */
.scr-head,
.scr-kpi,
.scr-main,
.scr-bottom { position: relative; z-index: 1; }

/* 卡片四角切角装饰：比整圈描边更「科技」，且不抢内容注意力 */
.kpi-card { position: relative; }

.kpi-card {
  cursor: grab;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.kpi-card:active {
  cursor: grabbing;
}

.kpi-card.is-dragging {
  opacity: 0.45;
  transform: scale(0.98);
}

.corner {
  position: absolute;
  width: 14px;
  height: 14px;
  border-color: var(--scr-ok);
  border-style: solid;
}

.corner-tl { top: 0; left: 0; border-width: 1.5px 0 0 1.5px; border-top-left-radius: 4px; }
.corner-br { right: 0; bottom: 0; border-width: 0 1.5px 1.5px 0; border-bottom-right-radius: 4px; }

/* KPI 数字：等宽数字 + 轻微发光，滚动时不会左右抖 */
.kpi-num {
  font-variant-numeric: tabular-nums;
  text-shadow: 0 0 22px var(--scr-glow-b);
}

/* ---------- 顶栏 ---------- */
.scr-head {
  display: flex;
  flex-shrink: 0;
  align-items: flex-end;
  justify-content: space-between;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--scr-line);
}

.scr-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.scr-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--scr-ok);
  box-shadow: 0 0 12px var(--scr-ok);
  animation: pulse 2.4s ease-in-out infinite;
}

@keyframes pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.35; }
}

h1 {
  margin: 0;
  font-size: clamp(22px, 1.9vw, 34px);
  font-weight: 700;
  letter-spacing: 1px;
}

.scr-sub {
  color: var(--scr-text-dim);
  font-size: clamp(12px, 0.95vw, 16px);
}

.scr-meta {
  display: flex;
  align-items: baseline;
  gap: 16px;
  font-size: clamp(12px, 0.9vw, 15px);
  color: var(--scr-text-dim);
}

.scr-time {
  font-size: clamp(18px, 1.5vw, 26px);
  font-weight: 600;
  color: var(--scr-text);
  font-variant-numeric: tabular-nums;
}

.scr-warn { color: var(--scr-bad); }

/* ---------- KPI ---------- */
.scr-kpi {
  display: grid;
  flex-shrink: 0;
  grid-template-columns: repeat(6, 1fr);
  gap: 16px;
}

.kpi-card {
  padding: 16px 16px;
  background: var(--scr-panel);
  border: 1px solid transparent;
  border-radius: 12px;
  /* 用 border-image 做渐变描边：比两个伪元素叠一层省 DOM，
     也不用 box-shadow 阴影动画（那个在低配电视上很吃 GPU）。 */
  border-image: linear-gradient(150deg,
    var(--scr-ok),
    var(--scr-accent) 45%,
    var(--scr-line) 72%,
    var(--scr-ok)) 1;
  box-shadow: var(--scr-shadow);
}

.kpi-label {
  font-size: clamp(13px, 0.95vw, 16px);
  color: var(--scr-text-dim);
}

.kpi-value {
  margin-top: 8px;
  font-size: clamp(30px, 2.8vw, 52px);
  font-weight: 700;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.kpi-unit {
  margin-left: 8px;
  font-size: clamp(13px, 1vw, 17px);
  font-weight: 400;
  color: var(--scr-text-dim);
}

.kpi-hint {
  margin-top: 8px;
  font-size: clamp(12px, 0.85vw, 14px);
  color: var(--scr-text-dim);
}

.kpi-hint.ok { color: var(--scr-ok); }
.kpi-hint.warn { color: var(--scr-warn); }
.kpi-hint.bad { color: var(--scr-bad); }

/* ---------- 主区 ---------- */
/* 主区按「实际有几个面板」自适应，不留白：
   3 个 → 3/4/3；2 个 → 4/6 或 5/5；1 个 → 占满。
   用 auto-fit 会按内容宽度分配，图表容器没有固有宽度会塌，所以用显式类。 */
.scr-main {
  display: flex;
  flex: 1 1 auto;
  gap: 16px;
  min-height: 0;
}

/* 有几个面板就均分几个：flex 基准 0 + min-width 0，
   容器再窄也不会被内容撑破，也不会出现某列空着 */
.scr-main > .panel {
  flex: 1 1 0;
  min-width: 0;
}

.panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 16px 16px;
  background: var(--scr-panel-2);
  border: 1px solid var(--scr-line);
  border-radius: 12px;
  box-shadow: var(--scr-shadow);
}

/* 面板标题左侧加一段发光竖条，视觉上把「标题区」和「图表区」分开 */
.panel-title {
  padding-left: 12px;
  position: relative;
}

.panel-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  width: 3px;
  height: 62%;
  transform: translateY(-50%);
  border-radius: 4px;
  background: linear-gradient(180deg, var(--scr-ok), transparent);
}

.panel-title {
  flex-shrink: 0;
  margin-bottom: 8px;
  font-size: clamp(14px, 1.05vw, 18px);
  font-weight: 600;
  color: var(--scr-title);
}

.chart {
  flex: 1;
  min-height: 0;
}

/* 环形图 + 圆心文字：文字用 HTML 浮在 canvas 上，主题切换时自动跟 CSS 变量走 */
.chart-ring-wrap {
  position: relative;
  flex: 1;
  min-height: 0;
}

.chart-ring-wrap .chart-ring {
  position: absolute;
  inset: 0;
}

.ring-center {
  position: absolute;
  top: 50%;
  left: 34%;
  transform: translate(-50%, -50%);
  text-align: center;
  pointer-events: none;
}

/* 单列时图居中，文字也跟着居中 */
.panel-ring.is-single .ring-center,
.scr-main.is-single .ring-center {
  left: 50%;
}

.ring-num {
  font-size: clamp(24px, 2vw, 36px);
  font-weight: 700;
  line-height: 1.1;
  color: var(--scr-title);
  font-variant-numeric: tabular-nums;
}

.ring-cap {
  margin-top: 4px;
  font-size: clamp(11px, 0.8vw, 13px);
  color: var(--scr-text-dim);
}

/* 免登录时趋势图与工单面板会隐藏，剩下的要占满整行，
   否则右边留一大块黑，看着像页面没加载完 */
.scr-main.is-single {
  grid-template-columns: 1fr;
}

.scr-bottom.is-single {
  grid-template-columns: 1fr;
}

/* ---------- 设备状态面板 ---------- */
.panel-devices {
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.dev-groups {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-bottom: 8px;
}

.dev-group {
  flex: 0 1 auto;
  min-width: 96px;
}

.dev-top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}

.dev-label {
  font-size: clamp(12px, 0.9vw, 15px);
  color: var(--scr-text-dim);
}

.dev-count {
  font-size: clamp(13px, 0.95vw, 16px);
  color: var(--scr-text-dim);
  font-variant-numeric: tabular-nums;
}

.dev-count b {
  margin-right: 4px;
  font-size: clamp(16px, 1.3vw, 22px);
  font-weight: 700;
  color: var(--scr-text-dim);
}

.dev-count b.is-on {
  color: var(--scr-ok);
}

.dev-count i {
  font-style: normal;
  opacity: 0.7;
}

.dev-bar {
  height: 4px;
  overflow: hidden;
  background: var(--scr-line);
  border-radius: 4px;
}

.dev-bar-in {
  height: 100%;
  border-radius: 4px;
  background: linear-gradient(90deg, var(--scr-ok), var(--scr-accent));
  transition: width 0.5s ease;
}

.dev-detail {
  display: flex;
  flex: 1 1 0;
  flex-direction: column;
  min-height: 120px;
  padding-top: 8px;
  border-top: 1px dashed var(--scr-line);
}

.dev-detail-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
}

.dev-detail-scroll::-webkit-scrollbar {
  width: 4px;
}

.dev-detail-scroll::-webkit-scrollbar-thumb {
  background: var(--scr-line-strong);
  border-radius: 4px;
}

.dev-dtype {
  margin-bottom: 8px;
}

.dev-dtype-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 4px;
}

.dev-dtype-name {
  font-size: clamp(12px, 0.88vw, 14px);
  font-weight: 600;
  color: var(--scr-title);
}

.dev-dtype-cnt {
  font-size: clamp(11px, 0.78vw, 13px);
  color: var(--scr-ok);
}

/* 一行一台设备：名字 / 位置 / 开了多久。
   名字允许省略，位置和时长固定宽度 —— 时长要对齐，扫一眼能比出哪台开得最久。 */
.dev-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 0;
  font-size: clamp(11px, 0.82vw, 13px);
  line-height: 1.5;
}

.dev-row-dot {
  flex-shrink: 0;
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--scr-ok);
}

.dev-row-name {
  flex: 1 1 auto;
  overflow: hidden;
  color: var(--scr-text);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dev-row-room {
  flex: 0 0 auto;
  max-width: 30%;
  overflow: hidden;
  color: var(--scr-text-dim);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dev-row-dur {
  flex: 0 0 auto;
  min-width: 62px;
  color: var(--scr-text-dim);
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.dev-active-title {
  flex-shrink: 0;
  margin-bottom: 8px;
  font-size: clamp(12px, 0.9vw, 14px);
  color: var(--scr-text-dim);
}

.dev-chips {
  display: flex;
  flex: 1 1 auto;
  flex-wrap: wrap;
  gap: 8px;
  align-content: flex-start;
  min-height: 0;
  overflow-y: auto;
  /* 滚动条细一点，别在电视上占掉一大条 */
  scrollbar-width: thin;
}

.dev-chips::-webkit-scrollbar {
  width: 4px;
}

.dev-chips::-webkit-scrollbar-thumb {
  background: var(--scr-line-strong);
  border-radius: 4px;
}

.dev-chip {
  padding: 4px 12px;
  font-size: clamp(11px, 0.82vw, 13px);
  color: var(--scr-text);
  background: color-mix(in srgb, var(--scr-accent) 10%, transparent);
  border: 1px solid var(--scr-line);
  border-radius: 999px;
}

.dev-chip i {
  font-style: normal;
  color: var(--scr-text-dim);
}

.dev-empty {
  font-size: clamp(12px, 0.85vw, 14px);
  color: var(--scr-text-dim);
}

/* ---------- 底区 ---------- */
.scr-bottom {
  display: flex;
  flex-shrink: 0;
  gap: 16px;
  height: clamp(150px, 19vh, 220px);
}

/* 两个面板按 3:2 分；只剩一个时占满（flex-grow 会自己铺开） */
.scr-bottom > .panel {
  flex: 3 1 0;
  min-width: 0;
}

.scr-bottom.is-single > .panel {
  flex: 1 1 100%;
}

.order-grid {
  display: grid;
  flex: 1;
  grid-template-columns: repeat(5, 1fr);
  align-items: center;
  gap: 8px;
}

.order-cell { text-align: center; }

.order-num {
  font-size: clamp(24px, 2.2vw, 40px);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.order-num.ok { color: var(--scr-ok); }
.order-num.warn { color: var(--scr-warn); }
.order-num.bad { color: var(--scr-bad); }

.order-label {
  margin-top: 4px;
  font-size: clamp(12px, 0.85vw, 14px);
  color: var(--scr-text-dim);
}

.todo-list {
  flex: 1;
  padding: 0;
  margin: 0;
  overflow: hidden;
  list-style: none;
}

.todo-list li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 0;
  border-bottom: 1px dashed var(--scr-line);
  font-size: clamp(13px, 0.95vw, 16px);
}

/* 单列（只有待办这一个面板）时改成横向流：
   两三条内容竖排会让右边空一大半，横过来每项占一份，视觉上是满的 */
/* 单列时用等分列而不是 flex-wrap：
   待办常常只有 1~3 条，flex-wrap 下每条只占自身宽度，右侧会空一大片；
   等分列能让每条撑满自己那一格，视觉上是满的。 */
.scr-bottom.is-single .todo-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 12px;
  align-content: flex-start;
}

.scr-bottom.is-single .todo-list li {
  padding: 8px 16px;
  background: var(--scr-panel);
  border: 1px solid var(--scr-line);
  border-radius: 8px;
  border-bottom: 1px solid var(--scr-line);
}

.todo-tag {
  flex-shrink: 0;
  padding: 4px 8px;
  border-radius: 4px;
  background: color-mix(in srgb, var(--scr-accent) 14%, transparent);
  color: var(--scr-accent);
  font-size: clamp(11px, 0.8vw, 13px);
}

.todo-tag.warn { background: color-mix(in srgb, var(--scr-warn) 16%, transparent); color: var(--scr-warn); }
.todo-tag.bad { background: color-mix(in srgb, var(--scr-bad) 16%, transparent); color: var(--scr-bad); }

.todo-text { color: var(--scr-text); }
.todo-empty { color: var(--scr-text-dim); }

/* 数据未到时轻微降透明度，避免电视上一片空白看着像挂了 */
.is-loading { opacity: 0.72; }

/* 无 token 提示：盖住整页，避免用户把 0 当成真实数据 */
.scr-token-tip {
  position: absolute;
  inset: 0;
  z-index: 5;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: var(--scr-bg-1);
}

.scr-token-box {
  max-width: 560px;
  padding: 28px 32px;
  text-align: left;
  background: var(--scr-panel);
  border: 1px solid var(--scr-line);
  border-radius: 12px;
  box-shadow: var(--scr-shadow);
}

.scr-token-box h2 {
  margin: 0 0 12px;
  font-size: clamp(20px, 1.6vw, 28px);
  color: var(--scr-title);
}

.scr-token-box p {
  margin: 8px 0;
  font-size: clamp(13px, 1vw, 16px);
  line-height: 1.7;
  color: var(--scr-text-dim);
}

.scr-token-box code {
  padding: 2px 6px;
  border-radius: 4px;
  background: color-mix(in srgb, var(--scr-accent) 12%, transparent);
  color: var(--scr-accent);
}

/* ---------- 分辨率适配 ----------
   大屏的主战场是 1920×1080，其次 1366×768 的老电视棒；
   390/844 是店长用手机临时看数据，此时必须允许纵向滚动，
   否则固定 100dvh + overflow:hidden 会把一半卡片直接裁掉。 */
@media (min-width: 1800px) {
  .screen-root { padding: 20px 32px 28px; gap: 20px; }
  .scr-kpi { gap: 20px; }
  .scr-main { gap: 20px; }
  .scr-bottom { gap: 20px; }
}

@media (max-width: 1366px) {
  .screen-root { padding: 12px 16px 16px; gap: 12px; }
  .scr-kpi { gap: 12px; }
  .scr-main { gap: 12px; }
  .scr-bottom { height: clamp(136px, 18vh, 190px); gap: 12px; }
  .kpi-card { padding: 12px 14px; }
  .panel { padding: 12px 14px; }
}

@media (max-width: 900px) {
  .screen-root {
    height: auto;
    min-height: 100dvh;
    overflow-x: hidden;
    overflow-y: auto;
    gap: 12px;
  }

  .scr-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  .scr-meta {
    flex-wrap: wrap;
    gap: 6px 14px;
  }

  /* 844：两列 KPI，主区与底区改为纵向单列，页面整体可滚 */
  .scr-kpi {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .scr-main {
    flex-direction: column;
    gap: 10px;
  }

  .scr-main > .panel {
    flex: none;
    min-height: 240px;
  }

  .scr-bottom {
    flex-direction: column;
    height: auto;
    gap: 10px;
  }

  .scr-bottom > .panel {
    flex: none;
    min-height: 160px;
  }

  .ring-center { left: 50%; }
}

@media (max-width: 480px) {
  /* 390：单列 */
  .screen-root { padding: 10px 10px 14px; }
  .scr-kpi { grid-template-columns: minmax(0, 1fr); }
  .scr-main > .panel { min-height: 210px; }
  .order-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
  .scr-token-box { padding: 20px 18px; }
}
</style>
