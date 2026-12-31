/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

// 六维能力模型与题库。
// 维度取自门店经营的真实环节，不引用任何虚构人物姓名，导师用角色名。

export type DimKey = 'product' | 'solution' | 'delivery' | 'customer' | 'team' | 'digital'

export interface Dimension {
  key: DimKey
  name: string
  hint: string
}

export const DIMENSIONS: Dimension[] = [
  { key: 'product', name: '产品认知', hint: '选品、参数、卖点转化' },
  { key: 'solution', name: '方案设计', hint: '需求梳理、点位、报价' },
  { key: 'delivery', name: '施工交付', hint: '工序、验收、返工率' },
  { key: 'customer', name: '客户经营', hint: '获客、转化、复购' },
  { key: 'team', name: '团队管理', hint: '分工、培训、激励' },
  { key: 'digital', name: '数字运营', hint: '台账、看板、复盘' },
]

export type Score = Partial<Record<DimKey, number>>

export interface Option {
  label: string
  score: Score
}

export interface Question {
  id: number
  dim: DimKey
  title: string
  options: Option[]
}

export const QUESTIONS: Question[] = [
  {
    id: 1,
    dim: 'product',
    title: '客户问「这套方案为什么比别家贵三成」，你通常怎么答？',
    options: [
      { label: '讲品牌和用料，具体参数说不清', score: { product: 1 } },
      { label: '报出核心参数（协议 / 功率 / 寿命）并逐项对比', score: { product: 3 } },
      { label: '直接给折扣，先把单留下', score: { product: 0 } },
      { label: '说我们服务好、售后有保障', score: { product: 1 } },
    ],
  },
  {
    id: 2,
    dim: 'product',
    title: '厂家上了新品，你多久能给客户讲清楚卖点？',
    options: [
      { label: '当天就能讲，自己先试用过', score: { product: 3 } },
      { label: '一周内，看完资料就能讲', score: { product: 2 } },
      { label: '等厂家来门店培训', score: { product: 1 } },
      { label: '基本不主动讲，客户问才说', score: { product: 0 } },
    ],
  },
  {
    id: 3,
    dim: 'solution',
    title: '上门量房之后，方案以什么形式交给客户？',
    options: [
      { label: '口头说一遍，IM 发几张效果图', score: { solution: 1 } },
      { label: '平面点位图 + 设备清单', score: { solution: 2 } },
      { label: '点位图 + 场景联动表 + 分项报价', score: { solution: 3 } },
      { label: '照抄上一个相似户型，改个名字', score: { solution: 0 } },
    ],
  },
  {
    id: 4,
    dim: 'solution',
    title: '客户说「想全屋智能，但预算只有五万」，你怎么接？',
    options: [
      { label: '先砍功能，硬凑到五万', score: { solution: 1 } },
      { label: '分阶段：先做高频场景，预留扩展接口', score: { solution: 3 } },
      { label: '劝客户加预算，一次做到位', score: { solution: 1 } },
      { label: '按标准套餐报，超了再谈', score: { solution: 0 } },
    ],
  },
  {
    id: 5,
    dim: 'delivery',
    title: '项目完工后，验收环节怎么做？',
    options: [
      { label: '客户说行就行', score: { delivery: 1 } },
      { label: '逐项通电演示，客户签字', score: { delivery: 2 } },
      { label: '按验收清单逐项打勾 + 场景联调 + 交付手册', score: { delivery: 3 } },
      { label: '施工队自己试一遍就撤场', score: { delivery: 0 } },
    ],
  },
  {
    id: 6,
    dim: 'delivery',
    title: '返工最常见的原因是什么？',
    options: [
      { label: '说不清，每次都不一样', score: { delivery: 0 } },
      { label: '产品故障', score: { delivery: 1 } },
      { label: '点位或尺寸没复核', score: { delivery: 2 } },
      { label: '有记录，能说出前三类并已改进工序', score: { delivery: 3 } },
    ],
  },
  {
    id: 7,
    dim: 'customer',
    title: '一个月里，有多少客户是老客主动介绍来的？',
    options: [
      { label: '没有统计过', score: { customer: 0 } },
      { label: '偶尔有，靠运气', score: { customer: 1 } },
      { label: '有，大约占两成', score: { customer: 2 } },
      { label: '有转介绍机制（老客权益 / 案例），占比稳定', score: { customer: 3 } },
    ],
  },
  {
    id: 8,
    dim: 'customer',
    title: '客户到店留资后，跟进节奏是怎样的？',
    options: [
      { label: '想起才跟，没有固定节奏', score: { customer: 0 } },
      { label: '当天回访一次', score: { customer: 1 } },
      { label: '按 1 / 3 / 7 天节奏跟进，并记录结果', score: { customer: 3 } },
      { label: '等客户主动联系', score: { customer: 0 } },
    ],
  },
  {
    id: 9,
    dim: 'team',
    title: '门店里「出方案」这件事由谁负责？',
    options: [
      { label: '老板一个人扛', score: { team: 1, digital: 0 } },
      { label: '销售兼着做', score: { team: 1, digital: 1 } },
      { label: '有专职方案岗，且有模板库', score: { team: 3, digital: 2 } },
      { label: '谁接到谁做，没有标准', score: { team: 0, digital: 0 } },
    ],
  },
  {
    id: 10,
    dim: 'digital',
    title: '你怎么判断这个月哪类客户最赚钱？',
    options: [
      { label: '凭感觉', score: { digital: 0 } },
      { label: '看总流水', score: { digital: 1 } },
      { label: '有台账，能按客户类型 / 品类拆分', score: { digital: 2, customer: 1 } },
      { label: '有看板，能看转化率、客单价、毛利率并按周复盘', score: { digital: 3, customer: 2 } },
    ],
  },
]

export interface Mentor {
  id: string
  name: string
  focus: string
  intro: string
}

export const MENTORS: Mentor[] = [
  {
    id: 'solution',
    name: '方案导师',
    focus: '方案设计 · 产品认知',
    intro: '擅长把客户模糊的需求翻译成可报价、可施工、可验收的方案，重点补点位复核与分阶段设计。',
  },
  {
    id: 'delivery',
    name: '交付导师',
    focus: '施工交付 · 团队管理',
    intro: '擅长把返工率压下来：验收清单、工序卡点、工人分工与培训，一个项目一套交付手册。',
  },
  {
    id: 'growth',
    name: '增长导师',
    focus: '客户经营 · 数字运营',
    intro: '擅长用台账和看板做客户分层与跟进节奏，把转介绍做成机制而不是运气。',
  },
]

// 每个维度对应一条可执行的改进动作，结果页按最弱两项取用。
export const ADVICE: Record<DimKey, string> = {
  product: '把主推的三类产品各写一张「参数对比卡」，含协议、功率、寿命、竞品差异，销售随身带。',
  solution: '固定一份方案模板：点位图 + 场景联动表 + 分项报价，交付前必须过一遍点位复核。',
  delivery: '建验收清单（通电、联动、网络、外观、文档五项），客户逐项签字后才算完工。',
  customer: '把跟进节奏写死：留资当天、第 3 天、第 7 天各一次，用台账记录结果与下次时间。',
  team: '明确方案岗责任人，沉淀可复用的方案模板库，新人照模板出图，老手只做审核。',
  digital: '先建最小台账：客户来源、成交品类、客单价、毛利率四列，按周复盘一次。',
}
