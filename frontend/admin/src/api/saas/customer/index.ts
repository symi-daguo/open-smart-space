/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 客户状态：1 资源客户 2 意向客户 3 签约客户 4 流失 */
export const CUSTOMER_STATUS = {
  1: { label: '资源客户', type: 'info' as const },
  2: { label: '意向客户', type: 'warning' as const },
  3: { label: '签约客户', type: 'success' as const },
  4: { label: '流失', type: 'danger' as const }
}

/** 客户池状态：1 私海（已分配） 2 公海（未分配，谁都能捞） */
export const CUSTOMER_POOL_STATUS = {
  1: { label: '私海', type: 'success' as const },
  2: { label: '公海', type: 'info' as const }
}

/** 跟进方式：phone 电话 / wechat 微信 / visit 到店/上门 / other 其他 */
export const FOLLOW_TYPE = {
  phone: { label: '电话' },
  wechat: { label: '微信' },
  visit: { label: '到店/上门' },
  other: { label: '其他' }
} as const

/** 丢单/流失原因：price 价格 / competitor 竞品 / budget 预算 / delay 拖延 / no_need 无需求 / other 其他 */
export const LOST_REASON = {
  price: { label: '价格' },
  competitor: { label: '竞品' },
  budget: { label: '预算不足' },
  delay: { label: '拖延犹豫' },
  no_need: { label: '无需求' },
  other: { label: '其他' }
} as const

/** 跟进方式 / 丢单原因的中文兜底（未知编码显示「其他」） */
export const followTypeLabel = (code?: string) =>
  (code && FOLLOW_TYPE[code as keyof typeof FOLLOW_TYPE]?.label) || '其他'

export const lostReasonLabel = (code?: string) =>
  (code && LOST_REASON[code as keyof typeof LOST_REASON]?.label) || '其他'

export interface CustomerVO {
  id?: number
  deptId?: number
  ownerId?: number
  ownerName?: string
  customerNo?: string
  name: string
  companyName?: string
  projectName?: string
  phone?: string
  regionCode?: string
  address?: string
  status?: number
  level?: number
  areaSize?: number
  houseType?: string
  channelId?: number
  sourceId?: number
  priceLevelId?: number
  stage?: string
  demand?: string
  remark?: string
  nextFollowTime?: string
  /** 丢单/流失原因编码 */
  lostReason?: string
  /** 丢单补充说明 */
  lostNote?: string
  /** 标记流失时间 */
  lostTime?: string
  createTime?: string
  // 客户池
  poolStatus?: number
  assignTime?: string
  /** 最近一次退回公海的时间；为空表示从未退回过（列表回退显示 createTime） */
  releaseTime?: string
  lastFollowTime?: string
  reclaimCount?: number
  /** 扩展字段值（key = 字段编码）；只有详情接口会返回 */
  fieldValues?: Record<string, string>
}

/** 批量操作结果（捞取 / 退回公海 / 分配） */
export interface CustomerBatchResultVO {
  success: number
  failed: number
  details: string[]
}

/** 客户池统计 */
export interface CustomerPoolStatVO {
  poolCount: number
  privateCount: number
  myCount: number
  unassignedToday: number
}

/** 离职转移结果 / 预览 */
export interface CustomerTransferResultVO {
  customerCount: number
  projectCount: number
  taskCount: number
}

// 客户分页
export const getCustomerPage = async (params: any) => {
  return await request.get({ url: '/saas/customer/page', params })
}

// 客户详情
export const getCustomer = async (id: number) => {
  return await request.get({ url: '/saas/customer/get?id=' + id })
}

// 新增客户
export const createCustomer = async (data: CustomerVO) => {
  return await request.post({ url: '/saas/customer/create', data })
}

// 修改客户
export const updateCustomer = async (data: CustomerVO) => {
  return await request.put({ url: '/saas/customer/update', data })
}

// 删除客户
export const deleteCustomer = async (id: number) => {
  return await request.delete({ url: '/saas/customer/delete?id=' + id })
}

// 批量删除
export const deleteCustomerList = async (ids: number[]) => {
  return await request.delete({ url: '/saas/customer/delete-list?ids=' + ids.join(',') })
}

// ==================== 客户池 / 分配 / 离职转移 ====================

// 客户池（公海）分页
export const getCustomerPoolPage = async (params: any) => {
  return await request.get({ url: '/saas/customer/pool/page', params })
}

// 捞取客户（分给当前登录人）；返回逐条成功/失败明细
export const claimCustomers = async (ids: number[]): Promise<CustomerBatchResultVO> => {
  return await request.post({ url: '/saas/customer/pool/claim?ids=' + ids.join(',') })
}

// 分配给指定业务员
export const assignCustomers = async (
  ids: number[],
  ownerId: number
): Promise<CustomerBatchResultVO> => {
  return await request.post({ url: '/saas/customer/pool/assign', data: { ids, ownerId } })
}

// 退回公海
export const releaseCustomers = async (ids: number[]): Promise<CustomerBatchResultVO> => {
  return await request.post({ url: '/saas/customer/pool/release?ids=' + ids.join(',') })
}

// 客户池统计（公海 / 私海 / 我的客户 / 今日新增未分配）
export const getCustomerPoolStat = async (): Promise<CustomerPoolStatVO> => {
  return await request.get({ url: '/saas/customer/pool/stat' })
}

// 离职转移预览（只统计不写库）
export const getTransferPreview = async (
  params: any
): Promise<CustomerTransferResultVO> => {
  return await request.get({ url: '/saas/customer/transfer/preview', params })
}

// 离职转移
export const transferCustomers = async (
  data: any
): Promise<CustomerTransferResultVO> => {
  return await request.post({ url: '/saas/customer/transfer', data })
}

// ==================== 批量导入 / 导出 ====================

/**
 * 导入预检结果
 *
 * duplicateRows 单独给一个数：客户导入最常见的失败是「这个人之前录过了」，
 * 混在几百条错误里用户看不出问题集中在哪，会以为是自己表头写错了。
 */
export interface CustomerImportPrecheckVO {
  /** 文件里的数据行数（不含表头、不含空行） */
  totalRows: number
  /** 可导入行数 */
  validRows: number
  /** 有问题的行数（含重复行） */
  invalidRows: number
  /** 其中手机号重复的行数（文件内重复 + 库里已存在） */
  duplicateRows: number
  /** 错误总条数；errors 只返回前 100 条 */
  errorCount: number
  recognizedColumns: string[]
  unrecognizedColumns: string[]
  errors: { row: number; field: string; value: string; reason: string }[]
  sampleRows: Record<string, any>[]
  tips: string[]
}

/** 导入执行结果 */
export interface CustomerImportResultVO {
  inserted: number
  failed: number
  failedDetails: { row: number; reason: string }[]
  batchCount: number
  failedBatches: number[]
  costMs: number
  tips: string[]
}

/** 下载导入模板（CSV，UTF-8 带 BOM） */
export const downloadCustomerImportTemplate = async () => {
  // 后端返回 CSV blob，拦截器对 blob 直接返回数据本身
  return await request.download({ url: '/saas/customer/import/template' })
}

/** 导入预检：只解析校验不写库，返回错误明细（带行号） */
export const precheckCustomerImport = async (file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  const res: any = await request.upload({
    url: '/saas/customer/import/precheck',
    data: formData
  })
  return res.data as CustomerImportPrecheckVO
}

/** 导入执行：每 500 行一批独立事务，部分成功也会保存 */
export const executeCustomerImport = async (file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  const res: any = await request.upload({
    url: '/saas/customer/import/execute',
    data: formData
  })
  return res.data as CustomerImportResultVO
}

/**
 * 导出客户（CSV，UTF-8 带 BOM）
 *
 * params 传列表页当前的筛选条件，后端按同样条件筛选，导出的是「当前筛选结果」而不是全库。
 */
export const exportCustomer = async (params?: any) => {
  return await request.download({ url: '/saas/customer/export', params })
}

// ==================== 客户自定义字段（原平台 /customer/customer-field） ====================

/**
 * 字段类型枚举
 *
 * 与后端 CustomerFieldTypeEnum 一一对应：text / number / date / select / multiselect。
 * 建表注释里还提过 file，但本项目没有客户附件上传通道，后端也没有实现，
 * 这里故意不列 —— 列了就会出现「选了附件类型却什么都传不上去」的死路。
 */
export const CUSTOMER_FIELD_TYPES = {
  text: { label: '文本', icon: 'ep:edit-pen' },
  number: { label: '数字', icon: 'ep:data-line' },
  date: { label: '日期', icon: 'ep:calendar' },
  select: { label: '单选', icon: 'ep:circle-check' },
  multiselect: { label: '多选', icon: 'ep:finished' }
} as const

export type CustomerFieldType = keyof typeof CUSTOMER_FIELD_TYPES

/** 字段定义 */
export interface CustomerFieldDefVO {
  id?: number
  /** 字段编码：租户内唯一，也是客户表单里 fieldValues 的 key */
  fieldKey: string
  fieldName: string
  fieldType: CustomerFieldType | string
  /** 仅 select / multiselect 有值 */
  options?: string[]
  required?: boolean
  visibleWeb?: boolean
  visibleMp?: boolean
  sort?: number
  /** 0 启用 1 停用 */
  status?: number
  createTime?: string
}

/**
 * 字段定义列表
 *
 * onlyEnabled 传 true 时只返回启用中的字段（客户新增/编辑弹窗用这个口径）。
 */
export const getCustomerFieldList = async (params?: { onlyEnabled?: boolean }) => {
  return await request.get({ url: '/saas/customer/field/list', params })
}

// 新增字段定义
export const createCustomerField = async (data: CustomerFieldDefVO) => {
  return await request.post({ url: '/saas/customer/field/create', data })
}

// 修改字段定义（改编码后端的值会跟着迁）
export const updateCustomerField = async (data: CustomerFieldDefVO) => {
  return await request.put({ url: '/saas/customer/field/update', data })
}

// 删除字段定义（连带清理该字段在所有客户上的值）
export const deleteCustomerField = async (id: number) => {
  return await request.delete({ url: '/saas/customer/field/delete?id=' + id })
}

// 批量排序：上下移 / 拖拽结束后一次性提交 [{id, sort}]
export const updateCustomerFieldSort = async (data: { id: number; sort: number }[]) => {
  return await request.put({ url: '/saas/customer/field/sort', data })
}

// ==================== 搜索字段（原平台 /customer/search-field） ====================

/**
 * 筛选维度类型
 *
 * 与后端 CustomerSearchFieldServiceImpl 的 TYPE_* 一一对应。
 * 注意：维度决定类型，后端不认前端传的 type —— 页面上这个类型只做展示。
 */
export const SEARCH_FIELD_TYPES = {
  1: { label: '文本' },
  2: { label: '下拉' },
  3: { label: '日期' },
  4: { label: '数值' }
} as const

/**
 * 各维度固定使用的类型（仅用于前端展示「这个维度是文本框还是下拉」）
 *
 * 与后端 SUPPORTED_KEYS 必须逐字一致。
 * 不一致的后果是「配置页显示下拉、客户列表渲染成输入框」，所以这里只用来美化提示，
 * 真正决定渲染方式的是 GET /supported-keys 返回的结果。
 *
 * 注意白名单里没有 name / phone / projectName / status / ownerId ——
 * 这 5 个是客户列表上的常驻筛选，不允许被配置页重复添加（否则会出现两个同名下拉）。
 */
export const SEARCH_FIELD_KEY_HINTS: Record<string, string> = {
  level: '客户级别（下拉，内置 A/B/C）',
  channelId: '渠道来源（下拉，取渠道表）',
  houseType: '房屋户型（下拉）',
  stage: '施工阶段（下拉）',
  areaSize: '房屋面积（数值区间）',
  nextFollowTime: '下次跟进（日期）'
}

export interface CustomerSearchFieldVO {
  id?: number
  /** 筛选维度键，必须是内置维度之一 */
  fieldKey: string
  fieldLabel: string
  /** 1 文本 2 下拉 3 日期 4 数值（后端按维度固定，前端只展示） */
  fieldType?: number
  /** 下拉候选；空数组表示用系统内置选项 */
  options?: string[]
  sort?: number
  /** 1 启用 0 停用 */
  enabled?: number
  createTime?: string
}

/** 搜索字段配置列表；onlyEnabled=true 只取启用项（客户列表筛选用） */
export const getSearchFieldList = async (params?: { onlyEnabled?: boolean }) => {
  return await request.get({ url: '/saas/customer/search-field/list', params })
}

/** 可用的筛选维度：fieldKey -> 固定类型 */
export const getSearchFieldSupportedKeys = async (): Promise<Record<string, number>> => {
  return await request.get({ url: '/saas/customer/search-field/supported-keys' })
}

export const createSearchField = async (data: CustomerSearchFieldVO) => {
  return await request.post({ url: '/saas/customer/search-field/create', data })
}

export const updateSearchField = async (data: CustomerSearchFieldVO) => {
  return await request.put({ url: '/saas/customer/search-field/update', data })
}

export const deleteSearchField = async (id: number) => {
  return await request.delete({ url: '/saas/customer/search-field/delete?id=' + id })
}

export const updateSearchFieldSort = async (data: { id: number; sort: number }[]) => {
  return await request.put({ url: '/saas/customer/search-field/sort', data })
}

// ==================== 渠道客户（原平台 /customer/channel） ====================

export interface CustomerChannelVO {
  id?: number
  name: string
  code?: string
  sort?: number
  /** 1 启用 0 停用 */
  enabled?: number
  createTime?: string
}

/**
 * 渠道转化统计
 *
 * conversionRate 是后端算好的 0~1 小数（0 分母已处理成 0），前端不要再除以 customerCount。
 */
export interface CustomerChannelStatVO {
  channelId: number
  channelName: string
  channelCode?: string
  enabled?: number
  customerCount: number
  dealCount: number
  dealAmount: number
  conversionRate: number
}

export const getCustomerChannelList = async (params?: { onlyEnabled?: boolean }) => {
  return await request.get({ url: '/saas/customer/channel/list', params })
}

/** 渠道转化统计（每个渠道一行，含零客户的渠道） */
export const getCustomerChannelStat = async (): Promise<CustomerChannelStatVO[]> => {
  return await request.get({ url: '/saas/customer/channel/stat' })
}

export const createCustomerChannel = async (data: CustomerChannelVO) => {
  return await request.post({ url: '/saas/customer/channel/create', data })
}

export const updateCustomerChannel = async (data: CustomerChannelVO) => {
  return await request.put({ url: '/saas/customer/channel/update', data })
}

export const deleteCustomerChannel = async (id: number) => {
  return await request.delete({ url: '/saas/customer/channel/delete?id=' + id })
}

// ==================== 门店预约（原平台 /customer/appointment） ====================

/** 预约状态：1 待确认 2 已确认 3 已到店 4 已取消 5 爽约 */
export const APPOINTMENT_STATUS = {
  1: { label: '待确认', type: 'warning' as const },
  2: { label: '已确认', type: 'primary' as const },
  3: { label: '已到店', type: 'success' as const },
  4: { label: '已取消', type: 'info' as const },
  5: { label: '爽约', type: 'danger' as const }
}

export interface CustomerAppointmentVO {
  id?: number
  deptId?: number
  customerId?: number
  customerName: string
  phone?: string
  appointTime?: string
  storeId?: number
  status?: number
  remark?: string
  createTime?: string
}

/** 预约分页：appointDate 传 'YYYY-MM-DD'，日历点某天时只传它 */
export const getAppointmentPage = async (params: any) => {
  return await request.get({ url: '/saas/customer/appointment/page', params })
}

export const getAppointment = async (id: number) => {
  return await request.get({ url: '/saas/customer/appointment/get?id=' + id })
}

export const createAppointment = async (data: CustomerAppointmentVO) => {
  return await request.post({ url: '/saas/customer/appointment/create', data })
}

export const updateAppointment = async (data: CustomerAppointmentVO) => {
  return await request.put({ url: '/saas/customer/appointment/update', data })
}

/**
 * 状态流转
 *
 * expectStatus 必传：后端用它做 UPDATE ... WHERE status = expectStatus，
 * 不带就会变成盲写（两个人同时点「已到店/已取消」时后写的静默覆盖前者）。
 */
export const updateAppointmentStatus = async (data: {
  id: number
  status: number
  expectStatus: number
}) => {
  return await request.put({ url: '/saas/customer/appointment/update-status', data })
}

export const deleteAppointment = async (id: number) => {
  return await request.delete({ url: '/saas/customer/appointment/delete?id=' + id })
}

// ==================== 客户设置（原平台 /customer/setting） ====================

export interface CustomerSettingDictVO {
  id?: number
  dictKey: string
  dictLabel: string
  sort?: number
  /** 1 启用 0 停用 */
  enabled?: number
  createTime?: string
}

export interface CustomerSettingGroupVO {
  dictKey: string
  dictLabel: string
  options: CustomerSettingDictVO[]
}

/** 6 组字典（含空组）；每组带全部选项（含停用项） */
export const getCustomerSettingGroups = async (): Promise<CustomerSettingGroupVO[]> => {
  return await request.get({ url: '/saas/customer/setting/groups' })
}

/** 某一组的选项（含停用） */
export const getCustomerSettingOptions = async (dictKey: string) => {
  return await request.get({
    url: '/saas/customer/setting/list',
    params: { dictKey }
  })
}

/** 某一组启用中的选项（客户表单下拉用） */
export const getCustomerSettingEnabledOptions = async (dictKey: string) => {
  return await request.get({
    url: '/saas/customer/setting/enabled',
    params: { dictKey }
  })
}

export const createCustomerSetting = async (data: CustomerSettingDictVO) => {
  return await request.post({ url: '/saas/customer/setting/create', data })
}

export const updateCustomerSetting = async (data: CustomerSettingDictVO) => {
  return await request.put({ url: '/saas/customer/setting/update', data })
}

export const deleteCustomerSetting = async (id: number) => {
  return await request.delete({ url: '/saas/customer/setting/delete?id=' + id })
}

export const updateCustomerSettingSort = async (data: { id: number; sort: number }[]) => {
  return await request.put({ url: '/saas/customer/setting/sort', data })
}

// ==================== 客户全景（跨模块关联聚合） ====================

/** 全景里的一条关联记录：不同模块字段含义略有差异，time 分别为创建 / 签署 / 更新时间 */
export interface CustomerOverviewItem {
  id?: number
  /** 业务单号 / 实体 ID */
  no?: string
  title?: string
  status?: number
  statusLabel?: string
  amount?: number
  extra?: string
  time?: string
}

export interface CustomerOverviewVO {
  id: number
  customerNo?: string
  name?: string
  /** 已脱敏的手机号（138****8000） */
  phone?: string
  projectName?: string
  address?: string
  status?: number
  level?: number
  stage?: string
  planCount: number
  contractCount: number
  signedContractCount: number
  signedContractAmount?: number
  projectCount: number
  ongoingProjectCount: number
  aftersaleCount: number
  openAftersaleCount: number
  deviceCount: number
  onlineDeviceCount: number
  plans: CustomerOverviewItem[]
  contracts: CustomerOverviewItem[]
  projects: CustomerOverviewItem[]
  aftersales: CustomerOverviewItem[]
  devices: CustomerOverviewItem[]
}

export const getCustomerOverview = async (id: number): Promise<CustomerOverviewVO> => {
  return await request.get({ url: '/saas/customer/overview?id=' + id })
}

// ==================== 跟进记录 / 丢单原因 ====================

/** 客户跟进记录 */
export interface FollowRecordVO {
  id?: number
  customerId?: number
  receptionId?: number
  followType?: string
  content?: string
  nextFollowTime?: string
  ownerId?: number
  ownerName?: string
  createTime?: string
}

/** 丢单原因统计项 */
export interface LostReasonStatVO {
  reason: string
  count: number
}

/** 某客户的跟进记录（跟进时间倒序） */
export const getFollowRecordList = async (customerId: number): Promise<FollowRecordVO[]> => {
  return await request.get({ url: '/saas/customer/follow/list', params: { customerId } })
}

/** 新增跟进记录；成功后后端会回填客户最近/下次跟进时间 */
export const createFollowRecord = async (data: {
  customerId: number
  receptionId?: number
  followType?: string
  content: string
  nextFollowTime?: string
}) => {
  return await request.post({ url: '/saas/customer/follow/create', data })
}

/** 删除跟进记录（逻辑删除） */
export const deleteFollowRecord = async (id: number) => {
  return await request.delete({ url: '/saas/customer/follow/delete?id=' + id })
}

/** 标记流失（丢单）：reason 为枚举编码，note 为补充说明 */
export const loseCustomer = async (data: { id: number; lostReason: string; lostNote?: string }) => {
  return await request.post({ url: '/saas/customer/lose', data })
}

/** 丢单原因分布统计（仅流失客户） */
export const getLostReasonStat = async (): Promise<LostReasonStatVO[]> => {
  return await request.get({ url: '/saas/customer/lose/stat' })
}

/** 超期未跟进客户（next_follow_time 早于当前且未流失，按下次跟进时间升序） */
export const getOverdueCustomers = async (limit = 5): Promise<CustomerVO[]> => {
  return await request.get({ url: '/saas/customer/follow/overdue', params: { limit } })
}
