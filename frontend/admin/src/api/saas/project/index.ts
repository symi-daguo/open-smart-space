/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 项目状态：1 待开工 2 施工中 3 已完成 4 已作废 */
export const PROJECT_STATUS = {
  1: { label: '待开工', type: 'info' as const },
  2: { label: '施工中', type: 'warning' as const },
  3: { label: '已完成', type: 'success' as const },
  4: { label: '已作废', type: 'danger' as const }
}

/**
 * 任务状态（矩阵里一格的状态）
 *
 * color 是矩阵色块用色，和 el-tag 的 type 是两套东西：
 * 色块要的是「一眼看出哪格没干」，tag 要的是语义色，不能混用。
 * 待开始灰 / 进行中橙 / 已完成绿 / 已验收蓝 / 已归档深灰
 */
export const TASK_STATUS = {
  0: { label: '待开始', color: '#c9cad6', text: '#5c5d6e', type: 'info' as const },
  1: { label: '进行中', color: '#f59e0b', text: '#fff', type: 'warning' as const },
  2: { label: '已完成', color: '#10b981', text: '#fff', type: 'success' as const },
  3: { label: '已验收', color: '#2157ac', text: '#fff', type: 'primary' as const },
  4: { label: '已归档', color: '#4b5563', text: '#fff', type: 'info' as const }
}

/** 模板配置里每个阶段的默认操作（新建模板时一键填入） */
export const DEFAULT_ACTIONS = ['派工', '开工', '完工', '验收', '签字']

/** 8 个标准施工节点 */
export const DEFAULT_STAGES = [
  '深化设计',
  '技术交底',
  '管线敷设',
  '现场勘查',
  '设备安装',
  '系统调试',
  '验收交付',
  '售后维护'
]

/** 默认模板 JSON，模板页「插入默认配置」用 */
export const DEFAULT_STAGES_JSON = JSON.stringify(
  DEFAULT_STAGES.map((name, index) => ({ name, sort: index + 1, actions: DEFAULT_ACTIONS })),
  null,
  2
)

export interface ProjectVO {
  id?: number | string
  deptId?: number | string
  projectNo?: string
  name: string
  customerId?: number | string
  customerName?: string
  planId?: number | string
  contractId?: number | string
  contractNo?: string
  signStatus?: number
  signTime?: string
  templateId?: number | string
  managerId?: number | string
  /** 项目经理姓名（后端批量回填，缺失时前端用用户名兜底） */
  managerName?: string
  status?: number
  startDate?: string
  planEndDate?: string
  address?: string
  progress?: number
  /** 下一项待办（无未完成任务时为 null） */
  nextTask?: ProjectTaskVO | null
  /** 封面图地址（无真实资源时为 null，前端线稿兜底） */
  coverUrl?: string | null
  createTime?: string
}

/** 阶段摘要：总数 / 已完成 / 进行中 / 未开始 / 下一项待办 */
export interface ProjectStageSummary {
  stageSort?: number
  stageName: string
  totalCount: number
  finishedCount: number
  inProgressCount: number
  pendingCount: number
  nextTask?: ProjectTaskVO | null
}

/** 项目总览：项目信息 + 任务列表 + 阶段摘要 */
export interface ProjectOverviewVO {
  project: ProjectVO
  nextTask?: ProjectTaskVO | null
  tasks: ProjectTaskVO[]
  stageSummary: ProjectStageSummary[]
}

export interface ProjectTaskVO {
  id?: number
  projectId?: number
  projectName?: string
  stageName?: string
  stageSort?: number
  action?: string
  actionSort?: number
  status?: number
  ownerId?: number
  startTime?: string
  endTime?: string
  remark?: string
}

/** 矩阵的一行：一个阶段 + 该阶段下的 5 个任务（按 actionSort 排好，缺格由后端补空任务） */
export interface TaskMatrixStage {
  stageSort?: number
  stageName: string
  tasks: ProjectTaskVO[]
}

export interface TaskMatrix {
  projectId: number
  projectName: string
  totalCount: number
  finishedCount: number
  progress: number
  /** 列头，一般是 派工/开工/完工/验收/签字，模板自定义时可能不同 */
  actions: string[]
  stages: TaskMatrixStage[]
}

export interface TemplateVO {
  id?: number
  name: string
  stages: string
  status?: number
  createTime?: string
}

// ============ 项目 ============
export const getProjectPage = async (params: any) => {
  return await request.get({ url: '/saas/project/page', params })
}

export const getProject = async (id: number | string) => {
  return await request.get({ url: '/saas/project/get?id=' + id })
}

/** 项目总览：项目信息 + 任务列表 + 阶段摘要（抽屉 / 卡片直达页使用） */
export const getProjectOverview = async (projectId: number | string): Promise<ProjectOverviewVO> => {
  return await request.get({ url: '/saas/project/overview?projectId=' + projectId })
}

export const createProject = async (data: ProjectVO) => {
  return await request.post({ url: '/saas/project/create', data })
}

export const updateProject = async (data: ProjectVO) => {
  return await request.put({ url: '/saas/project/update', data })
}

/** 状态只能走这个接口；创建/更新接口不再接受 status */
export const updateProjectStatus = async (id: number, status: number) => {
  return await request.put({ url: '/saas/project/status', data: { id, status } })
}

export const deleteProject = async (id: number) => {
  return await request.delete({ url: '/saas/project/delete?id=' + id })
}

export const deleteProjectList = async (ids: number[]) => {
  return await request.delete({ url: '/saas/project/delete-list?ids=' + ids.join(',') })
}

// ============ 施工矩阵 ============
export const getTaskMatrix = async (projectId: number): Promise<TaskMatrix> => {
  return await request.get({ url: '/saas/project/matrix?projectId=' + projectId })
}

export const updateTaskStatus = async (taskId: number, status: number) => {
  return await request.put({
    url: `/saas/project/task/update-status?taskId=${taskId}&status=${status}`
  })
}

/** 我的待办：不传 ownerId 时后端取当前登录人 */
export const getMyTasks = async (ownerId?: number): Promise<ProjectTaskVO[]> => {
  return await request.get({
    url: '/saas/project/my-tasks' + (ownerId ? '?ownerId=' + ownerId : '')
  })
}

// ============ 施工模板 ============
export const getTemplatePage = async (params: any) => {
  return await request.get({ url: '/saas/project-template/page', params })
}

export const getTemplate = async (id: number) => {
  return await request.get({ url: '/saas/project-template/get?id=' + id })
}

export const getTemplateList = async (): Promise<TemplateVO[]> => {
  return await request.get({ url: '/saas/project-template/list' })
}

export const createTemplate = async (data: TemplateVO) => {
  return await request.post({ url: '/saas/project-template/create', data })
}

export const updateTemplate = async (data: TemplateVO) => {
  return await request.put({ url: '/saas/project-template/update', data })
}

export const deleteTemplate = async (id: number) => {
  return await request.delete({ url: '/saas/project-template/delete?id=' + id })
}

// ============ 验收单 ============
// 状态值全部是整数枚举，中文只活在前端字典里（库里不存中文，改文案不用迁移数据）

type TagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

export const ACCEPTANCE_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '草稿', type: 'info' }, 2: { label: '待确认', type: 'warning' }, 3: { label: '已通过', type: 'success' },
  4: { label: '需整改', type: 'warning' }, 5: { label: '不通过', type: 'danger' }, 6: { label: '已作废', type: 'info' }
}

/** 验收单：状态 1 草稿 2 待确认 3 已通过 4 需整改 5 不通过 6 已作废 */
export interface AcceptanceVO {
  id: number
  acceptanceNo: string
  projectId: number
  projectName?: string
  projectStatus?: number
  stageName: string
  stageSort?: number
  status: number
  statusLabel?: string
  signerName?: string
  signerPhone?: string
  signImage?: string
  photos?: string[]
  reworkRemark?: string
  acceptTime?: string
  operatorId?: number
  operatorName?: string
  confirmUserId?: number
  confirmUserName?: string
  confirmTime?: string
  confirmRemark?: string
  remark?: string
  createTime?: string
}

export const getAcceptancePage = async (params: any) =>
  await request.get({ url: '/saas/project/acceptance/page', params })

export const getAcceptance = async (id: number): Promise<AcceptanceVO> =>
  await request.get({ url: '/saas/project/acceptance/get', params: { id } })

export const createAcceptance = async (data: Partial<AcceptanceVO>) =>
  await request.post({ url: '/saas/project/acceptance/create', data })

export const updateAcceptance = async (data: Partial<AcceptanceVO>) =>
  await request.put({ url: '/saas/project/acceptance/update', data })

export const submitAcceptance = async (id: number) =>
  await request.put({ url: '/saas/project/acceptance/submit', params: { id } })

/** 结论：1 通过 2 整改 3 不通过；状态由服务端翻译成 3/4/5 */
export const confirmAcceptance = async (data: { id: number; conclusion: number; reworkRemark?: string; confirmRemark?: string }) =>
  await request.put({ url: '/saas/project/acceptance/confirm', data })

export const cancelAcceptance = async (id: number, reason?: string) =>
  await request.put({ url: '/saas/project/acceptance/cancel', params: { id, reason } })

// ============ 派工单 ============

export const DISPATCH_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '待派单', type: 'info' }, 2: { label: '已派单', type: 'primary' }, 3: { label: '施工中', type: 'warning' },
  4: { label: '已完工', type: 'success' }, 5: { label: '已结算', type: 'success' }, 6: { label: '已作废', type: 'info' }
}

export const DISPATCH_WORKER_TYPE: Record<number, string> = { 1: '内部员工', 2: '外部师傅' }

/** 派工单来源 */
export const DISPATCH_SOURCE: Record<number, string> = {
  1: '自有工人',
  2: '万师傅',
  3: '鲁班到家'
}

/**
 * 万师傅服务类目（文档「4、目前支持的服务类目和类型」）
 *
 * 只列本系统会用到的智能家居/家装常见类目，不是全量——
 * 全量里有商用设备、健身器材等我们用不上的，塞进来只会让下拉框变长。
 */
export const WANSHIFU_SERVE_CATEGORY: Record<number, string> = {
  1: '家具',
  2: '灯具',
  3: '智能家居',
  4: '卫浴',
  6: '门/窗',
  12: '浴霸',
  13: '净水器',
  14: '家电',
  15: '智能锁',
  17: '晾衣架',
  18: '窗帘'
}

/**
 * 万师傅服务类型（同上文档）
 *
 * 智能家居安装场景最常用的是 4=安装。
 * 注意 50019892 / 50019895 这两个大数字是对方系统的特殊编码，不是笔误。
 */
export const WANSHIFU_SERVE_TYPE: Record<number, string> = {
  4: '安装',
  5: '维修',
  1: '送货到楼下',
  2: '送货到家',
  3: '送货到家并安装',
  9: '测量',
  17: '测量并安装',
  11: '拆机',
  18: '灯具安装',
  6: '返货',
  50019892: '上门检测',
  50019895: '清运'
}

export interface DispatchVO {
  id: number
  dispatchNo: string
  projectId: number
  projectName?: string
  stageName: string
  stageSort?: number
  status: number
  statusLabel?: string
  workerType?: number
  workerTypeLabel?: string
  workerUserId?: number
  workerDeptId?: number
  workerName?: string
  workerPhone?: string
  planStartDate?: string
  planEndDate?: string
  actualStartDate?: string
  actualEndDate?: string
  laborFee?: number
  assignerId?: number
  assignerName?: string
  assignTime?: string
  finishTime?: string
  settleTime?: string
  cancelReason?: string
  remark?: string
  createTime?: string

  // ---------- 第三方安装平台（万师傅） ----------
  source?: number
  sourceLabel?: string
  thirdOrderNo?: string
  thirdStatus?: string
  thirdMasterName?: string
  thirdMasterPhone?: string
  thirdFee?: number
  thirdSyncTime?: string
  /** 派单失败原因，前端直接展示 */
  thirdErrorMsg?: string
  serviceProvince?: string
  serviceCity?: string
  serviceCounty?: string
  serviceAddress?: string
  buyerName?: string
  buyerPhone?: string
  thirdServeCategory?: number
  thirdServeType?: number
}

/**
 * 把派工单提交到万师傅。
 *
 * 注意是异步的：返回成功只代表万师傅"接收了"，下单结果靠回调通知，
 * 所以提交后状态是「待确认」而不是「已派单」。
 */
export const submitDispatchToWanshifu = async (id: number) =>
  await request.post({ url: `/saas/wanshifu/dispatch/${id}/submit` })

/**
 * 批量提交派单到万师傅。
 *
 * 后端是逐条提交的：单条失败不影响其他，返回 Map{id: 结果}，
 * 前端可以精确提示"哪几条没提交成功、为什么"。
 */
export const batchSubmitToWanshifu = async (ids: number[]) =>
  await request.post({ url: '/saas/wanshifu/dispatch/batch-submit', data: ids })

/** 关闭万师傅订单（已指派师傅或已托管费用的单对方可能拒绝） */
export const cancelWanshifuOrder = async (id: number, reason?: string) =>
  await request.post({ url: `/saas/wanshifu/dispatch/${id}/cancel`, params: { reason } })

export const getDispatchPage = async (params: any) =>
  await request.get({ url: '/saas/project/dispatch/page', params })

export const getDispatch = async (id: number): Promise<DispatchVO> =>
  await request.get({ url: '/saas/project/dispatch/get', params: { id } })

export const createDispatch = async (data: { projectId: number; stageName: string; stageSort?: number; remark?: string }) =>
  await request.post({ url: '/saas/project/dispatch/create', data })

export const updateDispatch = async (data: { id: number; projectId: number; stageName: string; stageSort?: number; remark?: string }) =>
  await request.put({ url: '/saas/project/dispatch/update', data })

/** 派单：内部员工给 userId，外部师傅给姓名 + 电话 */
export const assignDispatch = async (data: {
  id: number
  workerType: number
  workerUserId?: number
  workerName?: string
  workerPhone?: string
  planStartDate?: string
  planEndDate?: string
  laborFee?: number
  remark?: string
}) => await request.put({ url: '/saas/project/dispatch/assign', data })

export const changeDispatchFee = async (id: number, laborFee: number) =>
  await request.put({ url: '/saas/project/dispatch/update-fee', params: { id, laborFee } })

export const startDispatch = async (id: number) =>
  await request.put({ url: '/saas/project/dispatch/start', params: { id } })

export const finishDispatch = async (id: number) =>
  await request.put({ url: '/saas/project/dispatch/finish', params: { id } })

export const settleDispatch = async (id: number, remark?: string) =>
  await request.put({ url: '/saas/project/dispatch/settle', params: { id, remark } })

export const cancelDispatch = async (id: number, reason?: string) => {
  return await request.put({ url: '/saas/project/dispatch/cancel', params: { id, reason } })
}

// ============ 巡检单 ============

export const INSPECTION_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '待巡检', type: 'info' }, 2: { label: '已巡检', type: 'success' }, 3: { label: '有整改项', type: 'warning' },
  4: { label: '整改完成', type: 'success' }, 5: { label: '已作废', type: 'info' }
}

export const INSPECTION_TYPE: Record<number, string> = { 1: '定期巡检', 2: '专项巡检', 3: '整改复检' }

export const INSPECTION_ISSUE_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '待整改', type: 'danger' },
  2: { label: '已整改', type: 'warning' },
  3: { label: '已复检', type: 'success' }
}

export interface InspectionItemVO {
  name: string
  qualified?: boolean | null
  remark?: string
  photos?: string[]
  dueDate?: string
}

export interface InspectionIssueVO {
  id: string | number
  inspectionId: string | number
  projectId: string | number
  description: string
  dueDate?: string
  status: number
  statusLabel?: string
  recheckNo?: string
  recheckTime?: string
  remark?: string
}

export interface InspectionVO {
  id: string | number
  inspectionNo: string
  projectId: string | number
  projectName?: string
  type: number
  typeLabel?: string
  status: number
  statusLabel?: string
  items?: InspectionItemVO[]
  inspectorId?: number
  inspectorName?: string
  inspectTime?: string
  conclusion?: string
  issueCount?: number
  remark?: string
  createTime?: string
  issues?: InspectionIssueVO[]
}

export const getInspectionPage = async (params: any) =>
  await request.get({ url: '/saas/project/inspection/page', params })

export const getInspection = async (id: string | number): Promise<InspectionVO> =>
  await request.get({ url: '/saas/project/inspection/get', params: { id } })

export const createInspection = async (data: { projectId: string | number; type: number; remark?: string }) =>
  await request.post({ url: '/saas/project/inspection/create', data })

export const updateInspection = async (data: { id: string | number; projectId: string | number; type: number; remark?: string }) =>
  await request.put({ url: '/saas/project/inspection/update', data })

/** 提交巡检结果：不合格项由服务端自动生成整改项 */
export const submitInspection = async (data: {
  id: string | number
  inspectorId?: string | number
  inspectorName?: string
  inspectTime?: string
  conclusion?: string
  items: InspectionItemVO[]
}) => await request.put({ url: '/saas/project/inspection/submit', data })

export const updateInspectionIssue = async (issueId: string | number, status: number, recheckNo?: string, remark?: string) =>
  await request.put({ url: '/saas/project/inspection/issue/update-status', params: { issueId, status, recheckNo, remark } })

export const cancelInspection = async (id: string | number, reason?: string) =>
  await request.put({ url: '/saas/project/inspection/cancel', params: { id, reason } })
