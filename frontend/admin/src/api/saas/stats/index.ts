/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

/**
 * 通用分组行
 *
 * 后端的五个统计页把所有「一个键 + 一个名字 + 条数 + 金额」的分组
 * （状态 / 渠道 / 业务员 / 门店 / 供应商 / 月份 / 收支分类）统一成这一个结构，
 * 前端因此只需要一套表格渲染逻辑。
 */
export interface CodeCount {
  /** 分组键：状态码 / yyyy-MM / id；渠道为空时是 null */
  code: string | null
  /** 显示名 */
  label: string
  /** 条数 */
  cnt: number
  /** 金额，没有金额概念的分组是 null */
  amount?: number
}

/** 一个月的收支 */
export interface MonthFinance {
  /** yyyy-MM */
  period: string
  revenue: number
  cost: number
  /** 可能为负（成本大于收入） */
  grossProfit: number
}

/** 工作台 */
export interface StatsDashboardVO {
  monthRevenue: number
  monthCost: number
  monthGrossProfit: number
  /** 百分比，1 位小数 */
  monthGrossRate: number
  monthSigned: number
  monthProjects: number
  pendingPurchase: number
  stockValue: number
  pendingAftersale: number
  deviceOnline: number
  deviceTotal: number
  trend: MonthFinance[]
}

/** 客户统计 */
export interface StatsCustomerVO {
  total: number
  byStatus: CodeCount[]
  byChannel: CodeCount[]
  byOwner: CodeCount[]
  monthNew: number
  lastMonthNew: number
  /** 上月为 0 时是 null，前端显示「—」 */
  newGrowthRate: number | null
}

/** 项目统计 */
export interface StatsProjectVO {
  total: number
  byStatus: CodeCount[]
  byDept: CodeCount[]
  monthAmount: number
  lastMonthAmount: number
  monthGrowthRate: number | null
}

/** 采购统计 */
export interface StatsPurchaseVO {
  total: number
  totalAmount: number
  byStatus: CodeCount[]
  topSuppliers: CodeCount[]
  monthlyTrend: CodeCount[]
}

/** 仓库库存行 */
export interface WarehouseStat {
  warehouseId: number
  warehouseName: string
  skuCount: number
  quantity: number
  amount: number
}

/** 滞销产品 */
export interface SlowMoving {
  productId: number
  productName: string
  quantity: number
  amount: number
  /**
   * null 表示从未出库。
   * 注意：后端把 LocalDateTime 序列化成时间戳（毫秒数），不是 "yyyy-MM-dd" 字符串，
   * 展示时必须走 formatDate()，不能直接 .slice()。
   */
  lastOutTime: number | string | null
  /** null 表示从未出库 */
  idleDays: number | null
}

/** 库存统计 */
export interface StatsStockVO {
  skuCount: number
  totalQuantity: number
  totalValue: number
  byWarehouse: WarehouseStat[]
  slowMoving: SlowMoving[]
  slowMovingDays: number
  monthOutQuantity: number
  avgQuantity: number
  turnoverRate: number
  turnoverNote: string
}

/** 财务统计 */
export interface StatsFinanceVO {
  revenue: number
  cost: number
  grossProfit: number
  grossRate: number
  trend: MonthFinance[]
  byCategory: CodeCount[]
}

/** 统计页通用查询条件 */
export interface StatsQuery {
  /** yyyy-MM-dd，不传默认本月 1 号 */
  startDate?: string
  /** yyyy-MM-dd，不传默认今天 */
  endDate?: string
  /** 门店编号，不传表示全部门店 */
  deptId?: number
}

// ============ 接口 ============

/** 工作台 KPI（固定本月 + 近 6 个月趋势） */
export const getStatsDashboard = async (): Promise<StatsDashboardVO> => {
  return await request.get({ url: '/saas/stats/dashboard' })
}

/** 客户统计 */
export const getCustomerStats = async (params: StatsQuery): Promise<StatsCustomerVO> => {
  return await request.get({ url: '/saas/stats/customer', params })
}

/** 项目统计 */
export const getProjectStats = async (params: StatsQuery): Promise<StatsProjectVO> => {
  return await request.get({ url: '/saas/stats/project', params })
}

/** 采购统计 */
export const getPurchaseStats = async (params: StatsQuery): Promise<StatsPurchaseVO> => {
  return await request.get({ url: '/saas/stats/purchase', params })
}

/** 库存统计 */
export const getStockStats = async (params: StatsQuery): Promise<StatsStockVO> => {
  return await request.get({ url: '/saas/stats/stock', params })
}

/** 财务统计 */
export const getFinanceStats = async (params: StatsQuery): Promise<StatsFinanceVO> => {
  return await request.get({ url: '/saas/stats/finance', params })
}

// ==================== 售后统计 ====================

/**
 * 售后统计查询条件
 *
 * 门店（deptId）走的是「工单所属客户的门店」：crm_aftersale 没有 dept_id 列，
 * 工单是跟着客户走的。客户被删除的工单只会出现在「全部门店」视图里。
 */
export interface StatsAftersaleQuery extends StatsQuery {
  /** 售后类型编号 */
  typeId?: number
  /** 工单状态 0~5 */
  status?: number
}

/** 售后 KPI */
export interface StatsAftersaleKpi {
  total: number
  pending: number
  processing: number
  finished: number
  /** 超时未处理：当前未完成且建单超过 slaHours，**不受日期区间限制** */
  overdue: number
  /** SLA 小时数（后端固定 72，页面上要显示出来，不能让用户猜口径） */
  slaHours: number
}

/** 趋势图上的一个点 */
export interface AftersaleTrendPoint {
  /** yyyy-MM-dd */
  date: string
  created: number
  finished: number
}

export interface StatsAftersaleTrend {
  days: number
  points: AftersaleTrendPoint[]
}

/** 师傅排行行 */
export interface StatsAftersaleWorker {
  userId: number
  userName: string
  cnt: number
  finishedCnt: number
  /** 平均处理时长（小时，接单 → 完工）；一单未完工时为 null */
  avgHours: number | null
}

/** 超时工单行 */
export interface StatsAftersaleOverdueTicket {
  id: number
  ticketNo: string
  customerName?: string
  typeName?: string
  assignUserId?: number
  assignUserName?: string
  status: number
  urgency?: number
  /** 后端把 LocalDateTime 序列化成时间戳（毫秒），展示必须走 formatDate()，不能 .slice() */
  createTime: number | string
  /** 已超时时长（小时） */
  overdueHours?: number
}

/** 售后统计整页数据（6 个接口合并后的结构） */
export interface StatsAftersaleVO {
  kpi: StatsAftersaleKpi
  trend: StatsAftersaleTrend
  byType: CodeCount[]
  bySource: CodeCount[]
  workerRank: StatsAftersaleWorker[]
  overdue: StatsAftersaleOverdueTicket[]
  /** 加载失败的区块名（空/缺省 = 全部成功），页面据此提示「部分数据加载失败」 */
  failed?: string[]
}

/** 6 个只读接口：label 直接给页面提示用 */
const AFTERSALE_STATS_BLOCKS = [
  { label: '工单指标', url: '/saas/stats/aftersale/kpi' },
  { label: '工单趋势', url: '/saas/stats/aftersale/trend' },
  { label: '类型分布', url: '/saas/stats/aftersale/by-type' },
  { label: '来源分布', url: '/saas/stats/aftersale/by-source' },
  { label: '师傅排行', url: '/saas/stats/aftersale/worker-rank' },
  { label: '超时清单', url: '/saas/stats/aftersale/overdue' }
]

/**
 * 售后统计整页数据
 *
 * 后端拆成 6 个只读接口，这里合并成一次 await。必须用 allSettled：
 * Promise.all 只要有一个 reject 就整体失败，一块 SQL 报错会让整页 KPI 变 0，
 * 用户会以为「这个月一单售后都没有」。失败的那块回填空值，并在 failed 里报出名字。
 */
export const getAftersaleStats = async (params: StatsAftersaleQuery): Promise<StatsAftersaleVO> => {
  const results = await Promise.allSettled(
    AFTERSALE_STATS_BLOCKS.map((block) => request.get({ url: block.url, params }))
  )
  const value = (index: number) => {
    const result = results[index]
    return result.status === 'fulfilled' ? result.value : undefined
  }
  const failed = AFTERSALE_STATS_BLOCKS.filter((_, i) => results[i].status === 'rejected').map((b) => b.label)
  return {
    kpi: value(0) ?? { total: 0, pending: 0, processing: 0, finished: 0, overdue: 0, slaHours: 72 },
    trend: value(1) ?? { days: 30, points: [] },
    byType: value(2) ?? [],
    bySource: value(3) ?? [],
    workerRank: value(4) ?? [],
    overdue: value(5) ?? [],
    failed
  }
}

// ==================== 工作台合并视图 ====================

/**
 * 工作台（一屏看完今天该干什么）
 *
 * 和 getStatsDashboard 的区别：那个是「详细统计页」（11 个数字 + 6 个月趋势），
 * 这个是「今天先干哪件事」。后端一个接口返回七块，前端不拼 6 个请求 ——
 * 六个请求各自的加载态、错误态、时序，最后会得到一张
 * 「有的块是今天的、有的块是十分钟前的」报表。
 *
 * 【null 的约定】算不出来的块是 null，不是 0。0 是「确实是零」，
 * 前端必须显示「—」，不能显示 0。
 */
export interface WorkbenchToday {
  newCustomers: number
  newCustomersPrev: number
  /** 环比 %；昨日为 0 时是 null */
  newCustomerRate: number | null
  dealAmount: number
  dealAmountPrev: number
  dealAmountRate: number | null
  receiptAmount: number
  receiptAmountPrev: number
  receiptRate: number | null
  newTickets: number
  newTicketsPrev: number
  newTicketRate: number | null
}

export interface WorkbenchMonth {
  signAmount: number
  receiptAmount: number
  /** 恒为 null：系统没有销售目标表，算不出来 */
  targetRate: number | null
  /** 算不出来的原因，页面在 tooltip 里显示 */
  targetNote?: string
  grossMarginRate?: number | null
  grossMarginNote?: string
  signedCustomers?: number
  teamMembers?: number
}

export interface WorkbenchPipeline {
  followCustomers: number
  pendingTickets: number
  pendingStockOut: number
  pendingPurchaseArrival: number
  unsignedProjects: number
}

export interface WorkbenchTrendPoint {
  /** yyyy-MM-dd */
  date: string
  revenue: number
  receipt: number
}

export interface WorkbenchCategorySlice {
  name: string
  amount: number
}

export interface WorkbenchProject {
  id: string
  name: string
  customerName?: string
  /** 0-100 */
  progress: number
  amount: number
  status: number
}

/** 当前项目下一项待办 */
export interface WorkbenchNextTask {
  id: string
  stageName?: string
  stageSort?: number
  action?: string
  actionSort?: number
  status?: number
  ownerId?: string
  /** 时间戳（毫秒）或 ISO 字符串；未开始/未完成时为 null */
  startTime?: number | string | null
  endTime?: number | string | null
}

/** 首屏当前项目主卡 */
export interface WorkbenchCurrentProject {
  id: string
  name: string
  projectNo?: string
  customerId?: string
  customerName?: string
  managerId?: string
  managerName?: string
  startDate?: string | null
  planEndDate?: string | null
  /** 0-100 */
  progress: number
  status?: number
  tasksTotal: number
  tasksFinished: number
  nextTask?: WorkbenchNextTask | null
  coverUrl?: string | null
}

/** 成员工作量行 */
export interface MemberWorkload {
  userId: string
  userName?: string | null
  unfinishedTasks: number
  totalTasks: number
  managingProjects: number
  projectNames?: string[]
}

/** 成员任务明细行 */
export interface MemberTask {
  id: string
  projectId?: string
  projectName?: string
  stageName?: string
  stageSort?: number
  action?: string
  actionSort?: number
  status?: number
  ownerId?: string
  startTime?: number | string | null
  endTime?: number | string | null
}

export interface WorkbenchAlert {
  /** 1 超时工单 2 库存低于安全值 3 签约超 30 天未回款 */
  type: number
  targetId?: string
  title: string
  content?: string
  /** 1 提醒 2 警告 3 严重 */
  level: number
}

export interface WorkbenchVO {
  today: WorkbenchToday
  month: WorkbenchMonth
  pipeline: WorkbenchPipeline | null
  trend: WorkbenchTrendPoint[]
  category: WorkbenchCategorySlice[]
  projects: WorkbenchProject[]
  alerts: WorkbenchAlert[]
  /** 当前项目主卡；无在建项目时为 null */
  currentProject: WorkbenchCurrentProject | null
  /** 账号配置提示；未挂部门等场景返回可读提示，无需提示时为 null */
  warning?: string | null
}

/** 工作台合并视图（固定「今天」，不接受日期参数） */
export const getStatsWorkbench = async (): Promise<WorkbenchVO> => {
  return await request.get({ url: '/saas/stats/workbench' })
}

/** 成员工作量（未完成 / 全部任务 + 在建管理项目数） */
export const getMemberWorkload = async (): Promise<MemberWorkload[]> => {
  return await request.get({ url: '/saas/stats/workbench/member-workload' })
}

/** 某成员作为负责人的任务明细（未完成优先） */
export const getMemberTasks = async (userId: string | number): Promise<MemberTask[]> => {
  return await request.get({ url: '/saas/stats/workbench/member-workload/tasks', params: { userId } })
}

// ==================== 工作台卡片配置 ====================

export interface WorkbenchWidgetVO {
  id?: number
  /** 稳定标识，如 kpi.month.sign */
  widgetKey: string
  /** kpi / chart / panel / table */
  widgetType: string
  label: string
  enabled: boolean
  sort: number
}

export const getWorkbenchWidgetList = async () => {
  return await request.get({ url: '/saas/stats/workbench/widget/list' })
}

export const saveWorkbenchWidgets = async (widgets: { widgetKey: string; enabled: boolean; sort: number }[]) => {
  return await request.put({ url: '/saas/stats/workbench/widget/save', data: { widgets } })
}

// ==================== 工作台日历 ====================

/** 日历事件类型：中文文案与图标由前端映射，后端只给 key */
export type CalendarEventKind =
  | 'project_start'
  | 'project_end'
  | 'task_start'
  | 'task_end'
  | 'dispatch_start'
  | 'appointment'
  | 'follow'

export interface CalendarEventVO {
  kind: CalendarEventKind
  title: string
  status?: string
  /** HH:mm；只有时刻有意义的来源才有 */
  time?: string
  bizId?: string
}

export interface CalendarDayVO {
  /** yyyy-MM-dd */
  date: string
  count: number
  items: CalendarEventVO[]
}

export interface WorkbenchCalendarVO {
  year: number
  month: number
  /** 今天 yyyy-MM-dd，前端用于高亮 */
  today: string
  total: number
  /** 只含有事件的天，空白天前端自己补 */
  days: CalendarDayVO[]
}

/**
 * 按月取日历事件
 *
 * 不传 year/month 就取本月 —— 日历打开时永远是「现在」，少一次参数拼装。
 */
export const getWorkbenchCalendar = async (params?: {
  year?: number
  month?: number
}): Promise<WorkbenchCalendarVO> => {
  return await request.get({ url: '/saas/stats/workbench/calendar', params })
}

/** 品类销售明细行（工作台品类下钻） */
export interface WorkbenchCategoryDetail {
  planId: string | number
  planNo?: string
  planName?: string
  productName?: string
  quantity?: number
  amount: number
  planCreateTime?: string
}

/** 品类销售明细（与工作台品类占比同口径：近 90 天已签约方案） */
export const getWorkbenchCategoryDetail = async (name: string): Promise<WorkbenchCategoryDetail[]> => {
  return await request.get({ url: '/saas/stats/workbench/category-detail', params: { name } })
}
