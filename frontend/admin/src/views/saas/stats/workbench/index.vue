<template>
  <div class="wb-page">
    <!-- ============ 顶部 ============ -->
    <div class="wb-head">
      <div class="wb-head__text">
        今天该干什么 · {{ todayText }}
        <span class="wb-head__sub">
          指标按「今天 / 本月」实时算；成交=签约项目金额，回款=收入凭证里的「回款」类
        </span>
      </div>
      <el-button :loading="loading" @click="loadData">
        <Icon icon="ep:refresh" class="mr-5px" /> 刷新
      </el-button>
    </div>

    <!-- 错误态：整页数据一个接口，失败就是整页失败，必须给重试入口 -->
    <el-alert v-if="error" type="error" :closable="false" show-icon title="工作台数据加载失败">
      <div>{{ error }}</div>
      <el-button link type="primary" @click="loadData">重试</el-button>
    </el-alert>

    <!-- ============ 一、今日四指标 ============ -->
    <div v-loading="loading" class="kpi-row">
      <div
        v-for="(card, ci) in visibleCards"
        :key="card.key"
        v-motion="fadeUpAt(ci)"
        class="kpi"
        :class="`is-${card.key}`"
      >
        <div class="kpi__label">{{ card.label }}</div>
        <div class="kpi__value">
          <!-- 有数值就滚动；未加载显示「—」，接口挂了不能显示 0 -->
          <MotionNumber
            v-if="card.num !== null"
            :value="card.num"
            :decimals="card.isMoney ? 2 : 0"
            :prefix="card.isMoney ? '¥' : ''"
            :duration="1"
          />
          <template v-else>—</template>
        </div>
        <div class="kpi__hint">
          <span>{{ card.prevText }}</span>
          <span class="kpi__rate" :class="rateClass(card.rate)">
            {{ rateText(card.rate) }}
          </span>
        </div>
      </div>
    </div>

    <!-- ============ 二、今天要干什么（首屏核心） ============ -->
    <!--
      放在今日指标正下方、本月指标之前，理由就是这页要回答的问题顺序：
      「今天该做什么」比「本月做了多少」更急 —— 月初第一周本月数据基本是 0，看了没用。
      日历默认选中今天，右侧直接列出今天的安排。
    -->
    <ContentWrap v-if="isOn('panel.calendar')">
      <WorkbenchCalendar />
    </ContentWrap>

    <!-- ============ 三、本月 ============ -->
    <ContentWrap>
      <MonthBar
        :month="data.month"
        :loaded="loaded"
        :show="{
          margin: isOn('kpi.month.gross_margin'),
          signed: isOn('kpi.month.signed_customers'),
          team: isOn('kpi.month.team')
        }"
      />
    </ContentWrap>

    <!-- ============ 四、趋势 + 待办 ============ -->
    <div class="two-col">
      <ContentWrap v-if="isOn('chart.trend')">
        <div class="block-head">
          <div class="block-head__title">近 30 天营收与回款</div>
          <div class="block-head__hint">营收 ≥ 回款：预收与其他收入不算回款</div>
        </div>
        <div v-loading="loading">
          <el-empty v-if="!loading && !hasTrend" :image-size="70" description="近 30 天没有收支数据" />
          <!-- v-if 而不是 v-show：v-show 的容器宽度是 0，echarts 会画成一条竖线 -->
          <TrendChart v-if="hasTrend" :labels="trendLabels" :series="trendSeries" height="300px" />
        </div>
      </ContentWrap>

      <ContentWrap v-if="isOn('panel.todo')">
        <TodoPanel :pipeline="data.pipeline" :loading="loading" />
      </ContentWrap>
    </div>

    <!-- ============ 五、在建项目 + (品类 + 告警) ============ -->
    <div class="two-col">
      <ContentWrap v-if="isOn('table.projects')">
        <ProjectTable :projects="data.projects" :loading="loading" />
      </ContentWrap>

      <div class="side-col">
        <ContentWrap>
          <div class="block-head">
            <div class="block-head__title">产品品类销售占比</div>
            <div class="block-head__hint">近 90 天创建的已签约方案</div>
          </div>
          <div v-loading="loading">
            <el-empty v-if="!loading && categoryData.length === 0" :image-size="60" description="暂无销售数据" />
            <DonutChart
              v-if="categoryData.length > 0"
              :data="categoryData"
              unit="销售额"
              value-format="money"
              height="220px"
            />
          </div>
        </ContentWrap>

        <ContentWrap>
          <AlertPanel :alerts="data.alerts" :loading="loading" />
        </ContentWrap>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { getStatsWorkbench, type WorkbenchVO } from '@/api/saas/stats'
import TrendChart from '../components/TrendChart.vue'
import { getWorkbenchWidgetList } from '@/api/saas/stats'
import DonutChart from '../aftersale/DonutChart.vue'
import MonthBar from './MonthBar.vue'
import TodoPanel from './TodoPanel.vue'
import ProjectTable from './ProjectTable.vue'
import AlertPanel from './AlertPanel.vue'
import WorkbenchCalendar from './WorkbenchCalendar.vue'
import { formatAmount } from '@/utils/format'
import { vMotion } from 'motion-v'
import MotionNumber from '@/components/MotionNumber/index.vue'
import { fadeUpAt } from '@/hooks/web/useMotionFx'

defineOptions({ name: 'SaasStatsWorkbench' })

useTitle('经营工作台')

const loading = ref(true)
const error = ref('')
/** 是否成功加载过至少一次：没加载过时所有数字显示「—」，不显示 0 */
const loaded = ref(false)

/**
 * 空骨架
 *
 * 所有块都给「空」而不是 undefined：模板里可以少写一层可选链，
 * 加载中也不会因为 data.today 是 undefined 直接抛错整页白屏。
 */
const emptyData = (): WorkbenchVO => ({
  today: {
    newCustomers: 0,
    newCustomersPrev: 0,
    newCustomerRate: null,
    dealAmount: 0,
    dealAmountPrev: 0,
    dealAmountRate: null,
    receiptAmount: 0,
    receiptAmountPrev: 0,
    receiptRate: null,
    newTickets: 0,
    newTicketsPrev: 0,
    newTicketRate: null
  },
  month: { signAmount: 0, receiptAmount: 0, targetRate: null, targetNote: '' },
  pipeline: null,
  trend: [],
  category: [],
  projects: [],
  alerts: []
})

const data = ref<WorkbenchVO>(emptyData())

const todayText = computed(() => {
  const now = new Date()
  return `${now.getFullYear()} 年 ${now.getMonth() + 1} 月 ${now.getDate()} 日`
})

const money = (value?: number) =>
  formatAmount(value)

/** null 是「算不出来 / 上期为 0」，显示「—」；0 就是 0% */
const rateText = (rate: number | null) => {
  if (rate === null || rate === undefined) return '—'
  return (Number(rate) > 0 ? '+' : '') + Number(rate).toFixed(1) + '%'
}

const rateClass = (rate: number | null) => {
  if (rate === null || rate === undefined) return ''
  if (Number(rate) > 0) return 'is-up'
  if (Number(rate) < 0) return 'is-down'
  return ''
}

/**
 * 今日四张卡
 *
 * 顺序按「钱在前面」排：成交额、回款是最贵的两个数字，
 * 新增客户和工单是过程量。老板第一眼要看到的是钱。
 */
/**
 * 卡片开关：由后台配置决定哪些上首页
 *
 * 默认 true —— 配置接口挂了也照常显示，不能因为「没读到配置」让工作台空一片。
 * 配置是「可选隐藏」，不是「必须放行」。
 */
const widgetEnabled = ref<Record<string, boolean>>({})
const isOn = (key: string) => widgetEnabled.value[key] !== false

const loadWidgets = async () => {
  try {
    const list: any = await getWorkbenchWidgetList()
    const map: Record<string, boolean> = {}
    for (const w of list || []) {
      map[w.widgetKey] = w.enabled !== false
    }
    widgetEnabled.value = map
  } catch {
    widgetEnabled.value = {}
  }
}

const cards = computed(() => {
  const t = data.value.today
  // 没加载过就是「—」：接口挂了还显示 0，等于告诉老板今天一单没开
  const deal = loaded.value ? '¥' + money(t.dealAmount) : '—'
  const receipt = loaded.value ? '¥' + money(t.receiptAmount) : '—'
  const customers = loaded.value ? String(t.newCustomers ?? 0) : '—'
  const tickets = loaded.value ? String(t.newTickets ?? 0) : '—'
  return [
    {
      key: 'deal',
      widgetKey: 'kpi.today.deal',
      label: '今日成交额',
      value: deal,
      num: loaded.value ? Number(t.dealAmount ?? 0) : null,
      isMoney: true,
      prevText: '昨日 ¥' + money(t.dealAmountPrev),
      rate: t.dealAmountRate
    },
    {
      key: 'receipt',
      widgetKey: 'kpi.today.receipt',
      label: '今日回款',
      value: receipt,
      num: loaded.value ? Number(t.receiptAmount ?? 0) : null,
      isMoney: true,
      prevText: '昨日 ¥' + money(t.receiptAmountPrev),
      rate: t.receiptRate
    },
    {
      key: 'customer',
      label: '今日新增客户',
      value: customers,
      num: loaded.value ? Number(t.newCustomers ?? 0) : null,
      isMoney: false,
      prevText: '昨日 ' + (t.newCustomersPrev ?? 0) + ' 个',
      rate: t.newCustomerRate
    },
    {
      key: 'ticket',
      label: '今日新增工单',
      value: tickets,
      num: loaded.value ? Number(t.newTickets ?? 0) : null,
      isMoney: false,
      prevText: '昨日 ' + (t.newTicketsPrev ?? 0) + ' 个',
      rate: t.newTicketRate
    }
  ]
})

const hasTrend = computed(() => (data.value.trend || []).length > 0)

/** 30 个日期标签太长，只显示「月-日」 */
const trendLabels = computed(() =>
  (data.value.trend || []).map((row) => (row.date || '').slice(5))
)

const trendSeries = computed(() => [
  {
    name: '营收',
    data: (data.value.trend || []).map((row) => Number(row.revenue ?? 0)),
    color: '#2157ac'
  },
  {
    name: '回款',
    data: (data.value.trend || []).map((row) => Number(row.receipt ?? 0)),
    color: '#67c23a'
  }
])

const categoryData = computed(() =>
  (data.value.category || []).map((row) => ({ name: row.name, value: Number(row.amount ?? 0) }))
)

const loadData = async () => {
  loading.value = true
  error.value = ''
  try {
    data.value = await getStatsWorkbench()
    loaded.value = true
  } catch (e: any) {
    // 保留上一份数据不动：刷新失败时把整页清空，等于让老板以为今天一分钱没收
    error.value = e?.message || '请检查网络后重试'
  } finally {
    loading.value = false
  }
}

const visibleCards = computed(() => cards.value.filter((c: any) => isOn(c.widgetKey)))

onMounted(() => {
  loadWidgets()
  loadData()
})
</script>

<style lang="scss" scoped>
.wb-page {
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  gap: 16px;

  /* 品牌底层：极淡的渐变光晕 + 细网格，只做氛围不抢数据。
     纯 CSS 生成，无图片依赖；深浅主题由 opacity 自适应（深色下更明显）。
     用 isolation + > * z-index 把内容抬到背景层之上，不影响任何布局与交互。 */
  &::before {
    content: '';
    position: absolute;
    inset: -12px;
    z-index: 0;
    pointer-events: none;
    background-image:
      radial-gradient(
        ellipse 62% 42% at 8% -4%,
        color-mix(in srgb, var(--brand-primary-base, #2157ac) 20%, transparent),
        transparent 72%
      ),
      radial-gradient(ellipse 52% 46% at 102% 102%, rgba(15, 169, 154, 0.13), transparent 72%),
      linear-gradient(rgba(138, 148, 195, 0.075) 1px, transparent 1px),
      linear-gradient(90deg, rgba(138, 148, 195, 0.075) 1px, transparent 1px);
    background-size: auto, auto, 48px 48px, 48px 48px;
    mask-image: linear-gradient(180deg, #000 0%, #000 88%, transparent 100%);
    -webkit-mask-image: linear-gradient(180deg, #000 0%, #000 88%, transparent 100%);
  }

  > * {
    position: relative;
    z-index: 1;
  }
}

.wb-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;

  &__text {
    position: relative;
    padding-left: 12px;
    font-size: 14px;
    font-weight: 600;
    color: var(--el-text-color-primary, #303133);

    &::before {
      content: '';
      position: absolute;
      top: 3px;
      bottom: 3px;
      left: 0;
      width: 3px;
      border-radius: 3px;
      background: linear-gradient(
        180deg,
        var(--brand-primary-base, #2157ac),
        var(--brand-accent, #0fa99a)
      );
    }
  }

  &__sub {
    margin-left: 8px;
    font-size: 12px;
    font-weight: 400;
    color: var(--el-text-color-placeholder, #a8abb2);
  }
}

.kpi-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

@media (width >= 1200px) {
  .kpi-row {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

.kpi {
  padding: 16px 16px;
  background: var(--el-bg-color, #fff);
  border: 1px solid var(--el-border-color-lighter, #ebeef5);
  border-radius: 8px;
  /*
   * 左侧 3px 语义竖条：项目里 plan/config、AftersaleDetail 的卡片都有，
   * 只有首页这 4 张 KPI 没有 —— 同一屏上有的有有的没有，看着像没做完。
   *
   * 用 inset box-shadow 而不是 border-left：border 是直角的，
   * 会把 border-radius: 8px 的左上/左下圆角顶出一个小直角（截图里能看到）。
   * 内阴影会顺着圆角走。颜色走 el 变量，不硬编码。
   */
  box-shadow: inset 3px 0 0 var(--el-border-color);

  &.is-deal {
    box-shadow: inset 3px 0 0 var(--el-color-primary);
  }

  &.is-receipt {
    box-shadow: inset 3px 0 0 var(--el-color-success);
  }

  &.is-customer {
    box-shadow: inset 3px 0 0 var(--el-color-info);
  }

  &.is-ticket {
    box-shadow: inset 3px 0 0 var(--el-color-warning);
  }

  &__label {
    font-size: 13px;
    color: var(--el-text-color-secondary, #909399);
  }

  &__value {
    margin-top: 8px;
    font-size: 26px;
    font-weight: 700;
    line-height: 1.15;
    color: var(--el-text-color-primary, #303133);
    font-variant-numeric: tabular-nums;
  }

  &__hint {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-top: 8px;
    font-size: 11px;
    color: var(--el-text-color-placeholder, #a8abb2);
  }

  &__rate {
    font-variant-numeric: tabular-nums;

    &.is-up {
      color: #67c23a;
    }

    &.is-down {
      color: #f56c6c;
    }
  }
}

.two-col {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}

@media (width >= 1200px) {
  .two-col {
    grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr);
  }
}

.side-col {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.block-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 8px;

  &__title {
    font-size: 14px;
    font-weight: 600;
    color: var(--el-text-color-primary, #303133);
  }

  &__hint {
    flex: 1;
    font-size: 12px;
    color: var(--el-text-color-placeholder, #a8abb2);
  }
}
</style>
