<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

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

    <!-- 账号配置提示：未挂部门账号只看到空部门数据，不静默不报错 -->
    <el-alert
      v-if="data.warning"
      class="wb-account-warning"
      type="warning"
      :closable="false"
      show-icon
      title="账号未配置所属部门"
      :description="data.warning"
    />

    <!-- ============ 零、当前项目主卡（首屏焦点） ============ -->
    <CurrentProjectCard :project="data.currentProject" :loading="loading && !loaded" />

    <!-- ============ 一、今日四指标（紧凑） ============ -->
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

    <!-- ============ 二、今天要干什么（日历 + 经营助手，均可折叠） ============ -->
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
          <div class="block-head__hint">营收 ≥ 回款：预收与其他收入不算回款；点击日期查看当日明细</div>
        </div>
        <div v-loading="loading">
          <el-empty v-if="!loading && !hasTrend" :image-size="70" description="近 30 天没有收支数据" />
          <!-- v-if 而不是 v-show：v-show 的容器宽度是 0，echarts 会画成一条竖线 -->
          <TrendChart
            v-if="hasTrend"
            :labels="trendLabels"
            :series="trendSeries"
            height="300px"
            clickable
            @item-click="onTrendChartClick"
          />
          <div v-if="trendActiveDays.length" class="wb-days">
            <button
              v-for="day in trendActiveDays"
              :key="day.date"
              type="button"
              class="wb-days__item"
              @click="openTrend(day)"
            >
              {{ day.date.slice(5) }}
              <span class="wb-days__amount">¥{{ money(day.revenue) }}</span>
            </button>
          </div>
        </div>
      </ContentWrap>

      <ContentWrap v-if="isOn('panel.todo')">
        <TodoPanel :pipeline="data.pipeline" :loading="loading" />
      </ContentWrap>
    </div>

    <!-- ============ 五、在建项目 + (品类 / 告警 / 成员工作量) ============ -->
    <div class="two-col">
      <ContentWrap v-if="isOn('table.projects')">
        <ProjectTable :projects="data.projects" :loading="loading" />
      </ContentWrap>

      <div class="side-col">
        <ContentWrap>
          <div class="block-head">
            <div class="block-head__title">产品品类销售占比</div>
            <div class="block-head__hint">近 90 天创建的已签约方案；点击品类查看方案明细</div>
          </div>
          <div v-loading="loading">
            <el-empty v-if="!loading && categoryData.length === 0" :image-size="60" description="暂无销售数据" />
            <DonutChart
              v-if="categoryData.length > 0"
              :data="categoryData.map((row) => ({ name: row.name, value: Number(row.amount ?? 0) }))"
              unit="销售额"
              value-format="money"
              height="220px"
              clickable
              @item-click="onCategoryChartClick"
            />
            <div v-if="categoryData.length" class="wb-categories">
              <button
                v-for="slice in categoryData"
                :key="slice.name"
                type="button"
                class="wb-categories__item"
                @click="openCategory(slice)"
              >
                <span class="wb-categories__name">{{ slice.name }}</span>
                <span class="wb-categories__amount">¥{{ money(slice.amount) }}</span>
              </button>
            </div>
          </div>
        </ContentWrap>

        <ContentWrap>
          <AlertPanel :alerts="data.alerts" :loading="loading" />
        </ContentWrap>

        <ContentWrap v-if="isOn('panel.workload')">
          <MemberWorkloadPanel />
        </ContentWrap>
      </div>
    </div>

    <!-- ============ 趋势当日明细抽屉 ============ -->
    <el-drawer v-model="trendDrawerOpen" :title="trendTitle" size="min(460px, calc(100vw - 16px))" append-to-body destroy-on-close>
      <el-empty v-if="!trendPoint || trendIsEmpty" :image-size="56" description="当天没有收支凭证" />
      <div v-else class="drill">
        <div class="drill__row">
          <span class="drill__label">当日营收</span>
          <span class="drill__value">¥{{ money(trendPoint.revenue) }}</span>
        </div>
        <div class="drill__row">
          <span class="drill__label">当日回款</span>
          <span class="drill__value">¥{{ money(trendPoint.receipt) }}</span>
        </div>

        <template v-if="canViewVoucher">
          <div class="drill__section">当日收入凭证</div>
          <el-alert v-if="trendDetailError" type="warning" :closable="false" show-icon :title="trendDetailError">
            <el-button link type="primary" @click="loadTrendDetail">重试</el-button>
          </el-alert>
          <div v-else v-loading="trendDetailLoading" class="drill__list">
            <el-empty v-if="!trendDetailLoading && trendVouchers.length === 0" :image-size="48" description="没有可展示的收入凭证" />
            <div v-for="v in trendVouchers" :key="String(v.id)" class="drill-item">
              <div class="drill-item__main">
                <span class="drill-item__title">{{ v.incomeType || '收入' }}</span>
                <span class="drill-item__sub">{{ v.voucherNo || '—' }} · {{ formatPayTime(v.payTime) }}</span>
              </div>
              <span class="drill-item__amount">¥{{ money(v.amount) }}</span>
            </div>
            <div v-if="trendTotal > trendVouchers.length" class="drill__more">
              仅展示前 {{ trendVouchers.length }} 条，共 {{ trendTotal }} 条
            </div>
          </div>
        </template>
        <el-alert
          v-else
          type="info"
          :closable="false"
          show-icon
          title="当前账号无财务凭证查看权限，仅展示当日汇总"
          class="drill__perm-alert"
        />
        <p class="drill__note">
          口径：营收 = 当日全部收入凭证；回款 = 收入凭证中「回款」类。明细来自财务收支凭证（已记账、收入类）。
        </p>
      </div>
    </el-drawer>

    <!-- ============ 品类明细抽屉 ============ -->
    <el-drawer v-model="categoryDrawerOpen" :title="categoryTitle" size="min(460px, calc(100vw - 16px))" append-to-body destroy-on-close>
      <el-empty v-if="!categorySlice || Number(categorySlice.amount ?? 0) <= 0" :image-size="56" description="该品类暂无销售汇总" />
      <div v-else class="drill">
        <div class="drill__row">
          <span class="drill__label">销售额</span>
          <span class="drill__value">¥{{ money(categorySlice.amount) }}</span>
        </div>
        <div class="drill__row">
          <span class="drill__label">占比</span>
          <span class="drill__value">{{ categoryShare }}%</span>
        </div>

        <div class="drill__section">方案明细</div>
        <el-alert v-if="categoryDetailError" type="warning" :closable="false" show-icon :title="categoryDetailError">
          <el-button link type="primary" @click="loadCategoryDetail">重试</el-button>
        </el-alert>
        <div v-else v-loading="categoryDetailLoading" class="drill__list">
          <el-empty v-if="!categoryDetailLoading && categoryDetails.length === 0" :image-size="48" description="该品类近 90 天暂无已签约方案明细" />
          <div v-for="d in categoryDetails" :key="`${d.planId}-${d.productName}`" class="drill-item">
            <div class="drill-item__main">
              <span class="drill-item__title">{{ d.productName || '未分类产品' }}</span>
              <span class="drill-item__sub">{{ d.planName || d.planNo || '方案' }} · 数量 {{ d.quantity ?? 0 }}</span>
            </div>
            <span class="drill-item__amount">¥{{ money(d.amount) }}</span>
          </div>
          <div v-if="categoryDetailLimitReached" class="drill__more">仅展示前 {{ categoryDetails.length }} 条</div>
        </div>
        <p class="drill__note">口径：近 90 天创建、已签约方案的明细按产品品类汇总；产品未分类计入「未分类」。</p>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, onMounted, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import {
  getStatsWorkbench,
  getWorkbenchCategoryDetail,
  type WorkbenchCategoryDetail,
  type WorkbenchCategorySlice,
  type WorkbenchTrendPoint,
  type WorkbenchVO
} from '@/api/saas/stats'
import { getFinanceVoucherPage, type FinanceVoucherVO } from '@/api/saas/finance/voucher'
import TrendChart from '../components/TrendChart.vue'
import { getWorkbenchWidgetList } from '@/api/saas/stats'
import DonutChart from '../aftersale/DonutChart.vue'
import MonthBar from './MonthBar.vue'
import TodoPanel from './TodoPanel.vue'
import ProjectTable from './ProjectTable.vue'
import AlertPanel from './AlertPanel.vue'
import WorkbenchCalendar from './WorkbenchCalendar.vue'
import CurrentProjectCard from './CurrentProjectCard.vue'
import MemberWorkloadPanel from './MemberWorkloadPanel.vue'
import { formatAmount } from '@/utils/format'
import { checkPermi } from '@/utils/permission'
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
  alerts: [],
  currentProject: null,
  warning: null
})

const data = ref<WorkbenchVO>(emptyData())

const todayText = computed(() => {
  const now = new Date()
  return `${now.getFullYear()} 年 ${now.getMonth() + 1} 月 ${now.getDate()} 日`
})

const money = (value?: number) => formatAmount(value)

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

/** 有收支的日期（两值全为 0 的天不出现在快捷入口里） */
const trendActiveDays = computed(() =>
  (data.value.trend || []).filter(
    (p) => Number(p.revenue ?? 0) > 0 || Number(p.receipt ?? 0) > 0
  )
)

/** 30 个日期标签太长，只显示「月-日」 */
const trendLabels = computed(() =>
  (data.value.trend || []).map((row) => (row.date || '').slice(5))
)

const trendSeries = computed(() => [
  {
    name: '营收',
    data: (data.value.trend || []).map((row) => Number(row.revenue ?? 0)),
    color: PALETTE['2157ac']
  },
  {
    name: '回款',
    data: (data.value.trend || []).map((row) => Number(row.receipt ?? 0)),
    color: PALETTE['67c23a']
  }
])

const categoryData = computed<WorkbenchCategorySlice[]>(() => data.value.category || [])

const categoryTotal = computed(() =>
  categoryData.value.reduce((sum, x) => sum + Number(x.amount ?? 0), 0)
)

// ==================== 下钻抽屉 ====================

const trendDrawerOpen = ref(false)
const trendPoint = ref<WorkbenchTrendPoint | null>(null)
const trendTitle = computed(() => (trendPoint.value ? `${trendPoint.value.date} 收支汇总` : '当日明细'))
const trendIsEmpty = computed(() =>
  !trendPoint.value ||
  (Number(trendPoint.value.revenue ?? 0) <= 0 && Number(trendPoint.value.receipt ?? 0) <= 0)
)
const trendDetailLoading = ref(false)
const trendDetailError = ref('')
const trendVouchers = ref<FinanceVoucherVO[]>([])
const trendTotal = ref(0)

/**
 * 财务凭证查看权限（与后端 /saas/finance/voucher/page 鉴权码一致）。
 * 无权限时抽屉只展示当日营收 / 回款汇总：不请求凭证接口、不抛红线错误，
 * 打开抽屉（而非仅按钮）就完成防御，避免进入下钻后才被后端 403 打回。
 */
const canViewVoucher = computed(() => checkPermi(['saas:finance:voucher:query']))

/** 凭证接口的 payTime 是毫秒时间戳（兼容字符串）；格式化到分钟，避免界面露出 epoch 数字 */
const formatPayTime = (value?: string | number) => {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

const nextDayText = (date: string) => {
  const d = new Date(`${date}T00:00:00`)
  d.setDate(d.getDate() + 1)
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${m}-${day}`
}

const loadTrendDetail = async () => {
  const date = trendPoint.value?.date
  // 权限二次防御：打开抽屉和请求接口前各判一次，无权限直接清空明细态，不发请求
  if (!date || !canViewVoucher.value) {
    trendDetailLoading.value = false
    trendDetailError.value = ''
    trendVouchers.value = []
    trendTotal.value = 0
    return
  }
  trendDetailLoading.value = true
  trendDetailError.value = ''
  try {
    const res: any = await getFinanceVoucherPage({
      pageNo: 1,
      pageSize: 20,
      bizType: 1,
      status: 0,
      payTimeBegin: `${date} 00:00:00`,
      payTimeEnd: `${nextDayText(date)} 00:00:00`
    })
    trendVouchers.value = res?.list || []
    trendTotal.value = Number(res?.total ?? trendVouchers.value.length)
  } catch (e: any) {
    trendVouchers.value = []
    trendTotal.value = 0
    trendDetailError.value = e?.message || '收支凭证明细加载失败'
  } finally {
    trendDetailLoading.value = false
  }
}

const openTrend = (point: WorkbenchTrendPoint) => {
  trendPoint.value = point
  trendVouchers.value = []
  trendTotal.value = 0
  trendDetailError.value = ''
  trendDetailLoading.value = false
  trendDrawerOpen.value = true
  // 无财务凭证权限：只展示当日汇总，不请求凭证明细接口
  if (canViewVoucher.value) loadTrendDetail()
}

const onTrendChartClick = (payload: { dataIndex: number }) => {
  const point = (data.value.trend || [])[payload.dataIndex]
  if (point) openTrend(point)
}

const categoryDrawerOpen = ref(false)
const categorySlice = ref<WorkbenchCategorySlice | null>(null)
const categoryTitle = computed(() => (categorySlice.value ? `${categorySlice.value.name} 品类汇总` : '品类明细'))
const categoryShare = computed(() => {
  if (!categorySlice.value || categoryTotal.value <= 0) return '0.0'
  return ((Number(categorySlice.value.amount ?? 0) / categoryTotal.value) * 100).toFixed(1)
})
const categoryDetailLoading = ref(false)
const categoryDetailError = ref('')
const categoryDetails = ref<WorkbenchCategoryDetail[]>([])
const categoryDetailLimitReached = computed(() => categoryDetails.value.length >= 100)

const loadCategoryDetail = async () => {
  const name = categorySlice.value?.name
  if (!name) return
  categoryDetailLoading.value = true
  categoryDetailError.value = ''
  try {
    categoryDetails.value = (await getWorkbenchCategoryDetail(name)) || []
  } catch (e: any) {
    categoryDetails.value = []
    categoryDetailError.value = e?.message || '品类明细加载失败'
  } finally {
    categoryDetailLoading.value = false
  }
}

const openCategory = (slice: WorkbenchCategorySlice) => {
  categorySlice.value = slice
  categoryDetails.value = []
  categoryDetailError.value = ''
  categoryDrawerOpen.value = true
  loadCategoryDetail()
}

const onCategoryChartClick = (payload: { name: string }) => {
  const slice = categoryData.value.find((x) => x.name === payload.name)
  if (slice) openCategory(slice)
}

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
        color-mix(in srgb, var(--brand-primary-base, var(--color-palette-2157ac)) 20%, transparent),
        transparent 72%
      ),
      radial-gradient(ellipse 52% 46% at 102% 102%, rgba(15, 169, 154, 0.13), transparent 72%),
      linear-gradient(rgba(138, 148, 195, 0.075) 1px, transparent 1px),
      linear-gradient(90deg, rgba(138, 148, 195, 0.075) 1px, transparent 1px);
    background-size: auto, auto, 48px 48px, 48px 48px;
    mask-image: linear-gradient(180deg, var(--color-palette-000000) 0%, var(--color-palette-000000) 88%, transparent 100%);
    -webkit-mask-image: linear-gradient(180deg, var(--color-palette-000000) 0%, var(--color-palette-000000) 88%, transparent 100%);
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

  @media (max-width: 640px) {
    align-items: flex-start;
    gap: 8px;

    &__text {
      flex: 1;
      min-width: 0;
      line-height: 1.5;
    }

    &__sub {
      display: block;
      margin-left: 0;
      margin-top: 2px;
      line-height: 1.5;
    }
  }

  &__text {
    position: relative;
    padding-left: 12px;
    font-size: 14px;
    font-weight: 600;
    color: var(--el-text-color-primary, var(--color-palette-303133));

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
        var(--brand-primary-base, var(--color-palette-2157ac)),
        var(--brand-accent, var(--color-palette-0fa99a))
      );
    }
  }

  &__sub {
    margin-left: 8px;
    font-size: 12px;
    font-weight: 400;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}

/* 账号配置提示条：窄屏（390px）下允许换行但不横向溢出，长提示按词/字断开 */
.wb-account-warning {
  width: 100%;
  min-width: 0;
  box-sizing: border-box;

  :deep(.el-alert__content) {
    min-width: 0;
  }

  :deep(.el-alert__description) {
    line-height: 1.5;
    overflow-wrap: break-word;
    word-break: break-word;
  }

  @media (max-width: 640px) {
    :deep(.el-alert__content) {
      row-gap: 4px;
    }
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
  padding: 12px 14px;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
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
    font-size: 12px;
    color: var(--el-text-color-secondary, var(--color-palette-909399));
  }

  &__value {
    margin-top: 6px;
    font-size: 24px;
    font-weight: 700;
    line-height: 1.15;
    color: var(--el-text-color-primary, var(--color-palette-303133));
    font-variant-numeric: tabular-nums;
  }

  &__hint {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-top: 6px;
    font-size: 11px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }

  &__rate {
    font-variant-numeric: tabular-nums;

    &.is-up {
      color: var(--color-palette-67c23a);
    }

    &.is-down {
      color: var(--color-palette-f56c6c);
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
    color: var(--el-text-color-primary, var(--color-palette-303133));
  }

  &__hint {
    flex: 1;
    font-size: 12px;
    color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  }
}

/* 趋势日期快捷入口 / 品类快捷入口 */
.wb-days,
.wb-categories {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.wb-days__item,
.wb-categories__item {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  min-height: 40px;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--el-text-color-primary, var(--color-palette-303133));
  cursor: pointer;
  background: var(--symi-surface-2, var(--color-palette-faf7f1));
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: 10px;

  &:hover,
  &:focus-visible {
    border-color: var(--symi-brand, var(--color-palette-2157ac));
    outline: 2px solid color-mix(in srgb, var(--symi-brand, var(--color-palette-2157ac)) 35%, transparent);
    outline-offset: 1px;
  }
}

.drill__perm-alert {
  margin-top: 4px;
}

.wb-days__amount,
.wb-categories__amount {
  font-size: 11px;
  color: var(--symi-muted, var(--color-palette-6b7280));
  font-variant-numeric: tabular-nums;
}

.wb-categories__name {
  max-width: 160px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

/* 下钻抽屉 */
.drill {
  display: flex;
  flex-direction: column;
  gap: 12px;

  &__row {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    padding: 10px 12px;
    background: var(--symi-surface-2, var(--color-palette-faf7f1));
    border-radius: 10px;
  }

  &__label {
    font-size: 13px;
    color: var(--symi-muted, var(--color-palette-6b7280));
  }

  &__value {
    font-size: 15px;
    font-weight: 700;
    color: var(--symi-ink, var(--color-palette-1f2937));
    font-variant-numeric: tabular-nums;
  }

  &__note {
    margin: 4px 0 0;
    font-size: 12px;
    line-height: 1.6;
    color: var(--symi-muted, var(--color-palette-6b7280));
  }
}

.drill__section {
  margin-top: 4px;
  font-size: 13px;
  font-weight: 600;
  color: var(--symi-ink, var(--color-palette-1f2937));
}

.drill__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 60px;
  max-height: 320px;
  overflow-y: auto;
}

.drill-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 10px;
  border: 1px solid var(--symi-border, var(--color-palette-e6dfd3));
  border-radius: 10px;
  background: var(--symi-surface, var(--color-palette-fffdf9));

  &__main {
    display: flex;
    flex-direction: column;
    gap: 2px;
    min-width: 0;
  }

  &__title {
    font-size: 13px;
    font-weight: 600;
    color: var(--symi-ink, var(--color-palette-1f2937));
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__sub {
    font-size: 12px;
    color: var(--symi-muted, var(--color-palette-6b7280));
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__amount {
    flex-shrink: 0;
    font-size: 13px;
    font-weight: 700;
    color: var(--symi-ink, var(--color-palette-1f2937));
    font-variant-numeric: tabular-nums;
  }
}

.drill__more {
  font-size: 12px;
  color: var(--symi-muted, var(--color-palette-6b7280));
  text-align: center;
  padding: 4px 0;
}

@media (prefers-reduced-motion: reduce) {
  .kpi,
  .wb-days__item,
  .wb-categories__item,
  .alert-item {
    transition: none;
  }
}
</style>
