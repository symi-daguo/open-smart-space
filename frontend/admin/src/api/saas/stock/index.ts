/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

// ============ 类型 ============

export interface WarehouseVO {
  id?: number
  name: string
  address?: string
  deptId?: number
  managerId?: number
  /** true 默认仓 false 普通仓（PG 列是 boolean，不是 1/0） */
  isDefault?: boolean
  status?: number
  createTime?: string
}

export interface StockBalanceVO {
  id: number
  warehouseId: number
  warehouseName?: string
  productId: number
  productName?: string
  productModel?: string
  productUnit?: string
  batchNo?: string
  quantity: number
  lockedQty: number
  availableQty: number
  costPrice?: number
  amount?: number
  alarmQty?: number
  prepareQty?: number
  warning?: boolean
  /** 流水汇总（入库 - 出库），账实核对的「实」 */
  flowQty?: number
  /** 账实差异 = 流水汇总 - 账面数量，0 表示对得上 */
  diffQty?: number
  /** 是否有账实差异，前端据此标红 */
  diff?: boolean
  updateTime?: string
}

/** 账实核对结果（GET /saas/stock/balance/check） */
export interface StockBalanceCheckVO {
  balanceCount: number
  mismatchCount: number
  diffTotal: number
  /** 有流水但没有余额行的 key 数 */
  flowOnlyCount: number
  rows: StockBalanceVO[]
}

export interface StockFlowVO {
  id: number
  warehouseId: number
  warehouseName?: string
  productId: number
  productName?: string
  productModel?: string
  productUnit?: string
  batchNo?: string
  bizType: string
  bizTypeLabel?: string
  /** 来源单号：采购入库存采购单号，领料存 PRJ-项目编号 */
  bizNo?: string
  /** 来源单据类型：1 采购 2 项目 3 调拨 4 盘点 5 其他，空 = 手工录入 */
  sourceType?: number
  sourceTypeLabel?: string
  direction: number
  quantity: number
  beforeQty?: number
  afterQty?: number
  costPrice?: number
  remark?: string
  creator?: string
  createTime?: string
}

export interface StockCapitalVO {
  productId: number
  productName?: string
  productModel?: string
  quantity: number
  amount: number
  percent: number
}

/** 入库/出库/调拨/领料共用 */
export interface StockChangeReq {
  warehouseId: number
  productId: number
  batchNo?: string
  quantity: number
  costPrice?: number
  toWarehouseId?: number
  projectId?: number
  /** 来源单号：选「采购入库」时填采购单号，选「项目领料」时可留空（后端补 PRJ-项目编号） */
  bizNo?: string
  /** 来源单据类型，见 STOCK_SOURCE_TYPE */
  sourceType?: number
  /** 关联采购单编号（雪花 ID 字符串透传，不做 Number() 防精度丢失）；不传 = 手工入库 */
  purchaseOrderId?: string | number
  remark?: string
}

// ============ 常量 ============

export const WAREHOUSE_STATUS = {
  0: { label: '启用', type: 'success' as const },
  1: { label: '停用', type: 'info' as const }
}

/** 四类单据：颜色区分方向 —— 入库/调拨入偏绿，出库/领料偏橙 */
export const STOCK_BIZ_TYPE = {
  IN: { label: '入库', type: 'success' as const },
  OUT: { label: '出库', type: 'warning' as const },
  TRANSFER: { label: '调拨', type: 'primary' as const },
  PICKOUT: { label: '领料', type: 'danger' as const }
}

export const STOCK_CHANGE_TYPE = {
  IN: { title: '入库', desc: '加库存，按加权平均重算成本价' },
  OUT: { title: '出库', desc: '减库存，可用量不足会被拒绝' },
  TRANSFER: { title: '调拨', desc: '出库仓减、入库仓加，生成两条流水' },
  PICKOUT: { title: '领料', desc: '减库存，并记到指定项目' }
}

/**
 * 来源单据类型，与后端 StockService.SOURCE_TYPE_* 一一对应。
 * 空值表示手工录入 —— 手工开的单没有上游单据，不要硬塞一个「其他」。
 */
export const STOCK_SOURCE_TYPE = {
  1: { label: '采购入库', type: 'primary' as const },
  2: { label: '项目领料', type: 'warning' as const },
  3: { label: '仓间调拨', type: 'success' as const },
  4: { label: '盘点调整', type: 'info' as const },
  5: { label: '其他', type: 'info' as const },
  /** 销售单出库（后端 SOURCE_TYPE_SALE）：与「项目领料」同为 OUT 流水，靠这一列区分 */
  6: { label: '销售出库', type: 'danger' as const }
}

// ============ 仓库 ============

export const getWarehousePage = async (params: any) => {
  return await request.get({ url: '/saas/stock/warehouse/page', params })
}

export const getWarehouseSimpleList = async () => {
  return await request.get({ url: '/saas/stock/warehouse/list-all-simple' })
}

export const createWarehouse = async (data: WarehouseVO) => {
  return await request.post({ url: '/saas/stock/warehouse/create', data })
}

export const updateWarehouse = async (data: WarehouseVO) => {
  return await request.put({ url: '/saas/stock/warehouse/update', data })
}

export const deleteWarehouse = async (id: number) => {
  return await request.delete({ url: '/saas/stock/warehouse/delete?id=' + id })
}

export const setDefaultWarehouse = async (id: number) => {
  return await request.put({ url: '/saas/stock/warehouse/set-default?id=' + id })
}

// ============ 库存查询 ============

export const getBalancePage = async (params: any) => {
  return await request.get({ url: '/saas/stock/balance/page', params })
}

export const getFlowPage = async (params: any) => {
  return await request.get({ url: '/saas/stock/flow/page', params })
}

/** 账实核对：账面数量 vs 流水汇总，返回有差异的行 */
export const getBalanceCheck = async (params?: any) => {
  return await request.get({ url: '/saas/stock/balance/check', params })
}

export const getWarningList = async () => {
  return await request.get({ url: '/saas/stock/warning' })
}

export const getCapitalOccupation = async () => {
  return await request.get({ url: '/saas/stock/capital-occupation' })
}

// ============ 四类单据 ============

export const stockIn = async (data: StockChangeReq) => {
  return await request.post({ url: '/saas/stock/in', data })
}

export const stockOut = async (data: StockChangeReq) => {
  return await request.post({ url: '/saas/stock/out', data })
}

export const stockTransfer = async (data: StockChangeReq) => {
  return await request.post({ url: '/saas/stock/transfer', data })
}

export const stockPickout = async (data: StockChangeReq) => {
  return await request.post({ url: '/saas/stock/pickout', data })
}

// ============ 库存盘点 ============

/** 盘点明细：一个「产品 + 批次」一行，创建盘点单时按余额快照生成 */
export interface StockTakeItemVO {
  id: number
  takeId: number
  productId: number
  productName?: string
  productModel?: string
  productUnit?: string
  /** 批次号，空表示不分批次 */
  batchNo?: string
  /** 账面数量（快照） */
  bookQty: number
  /** 实盘数量：null 表示还没盘；0 表示盘了但一件不剩 */
  actualQty?: number | null
  /** 差异 = 实盘 - 账面，正数盘盈、负数盘亏 */
  diffQty: number
  costPrice?: number
  diffAmount?: number
  remark?: string
}

export interface StockTakeVO {
  id: number
  takeNo: string
  warehouseId: number
  warehouseName?: string
  /** 1 草稿 2 盘点中 3 待审核 4 已审核 5 已作废 */
  status: number
  statusLabel?: string
  itemCount?: number
  bookQtyTotal?: number
  actualQtyTotal?: number
  profitQtyTotal?: number
  lossQtyTotal?: number
  profitAmount?: number
  lossAmount?: number
  operatorId?: number
  operatorName?: string
  submitTime?: string
  auditorId?: number
  auditorName?: string
  auditTime?: string
  auditRemark?: string
  remark?: string
  createTime?: string
  /** 明细，仅详情接口返回 */
  items?: StockTakeItemVO[]
}

/** 实盘数量批量提交：只传改动过的行 */
export interface StockTakeQtyItem {
  itemId: number
  actualQty: number
  remark?: string
}

/** el-tag 支持的语义色，写死成联合类型，模板里 :type 才不会因为 string 报类型错 */
type TagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

export const STOCK_TAKE_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '草稿', type: 'info' },
  2: { label: '盘点中', type: 'primary' },
  3: { label: '待审核', type: 'warning' },
  4: { label: '已审核', type: 'success' },
  5: { label: '已作废', type: 'info' }
}

export const getStockTakePage = async (params: any) => {
  return await request.get({ url: '/saas/stock/take/page', params })
}

export const getStockTake = async (id: number) => {
  return await request.get({ url: '/saas/stock/take/get', params: { id } })
}

export const createStockTake = async (data: {
  warehouseId: number
  productIds?: number[]
  remark?: string
}) => {
  return await request.post({ url: '/saas/stock/take/create', data })
}

export const saveStockTakeQty = async (data: {
  takeId: number
  items: StockTakeQtyItem[]
}) => {
  return await request.put({ url: '/saas/stock/take/update-items', data })
}

export const submitStockTake = async (id: number) => {
  return await request.put({ url: '/saas/stock/take/submit', params: { id } })
}

export const approveStockTake = async (id: number, auditRemark?: string) => {
  return await request.put({ url: '/saas/stock/take/approve', params: { id, auditRemark } })
}

export const cancelStockTake = async (id: number, reason?: string) => {
  return await request.put({ url: '/saas/stock/take/cancel', params: { id, reason } })
}

// ============ 出入库类型字典 ============

export interface StockInoutTypeVO {
  id?: number
  /** 与库存流水的 bizType 一致，例如 IN / OUT / TRANSFER / PICKOUT */
  code: string
  name: string
  /** 1 入 2 出（仅用于分组展示） */
  direction: number
  /** 系统内置：不可删，只可停用 */
  builtIn?: boolean
  sort?: number
  /** 0 启用 1 停用 */
  status?: number
  createTime?: string
}

export const STOCK_INOUT_DIRECTION: Record<number, string> = {
  1: '入库方向',
  2: '出库方向'
}

export const getInoutTypePage = async (params: any) => {
  return await request.get({ url: '/saas/stock/in-out-type/page', params })
}

/** 单据表单的类型下拉：只返回启用项；字典为空时后端会返回内置四种 */
export const getInoutTypeSimpleList = async () => {
  return await request.get({ url: '/saas/stock/in-out-type/list-all-simple' })
}

export const createInoutType = async (data: StockInoutTypeVO) => {
  return await request.post({ url: '/saas/stock/in-out-type/create', data })
}

export const updateInoutType = async (data: StockInoutTypeVO) => {
  return await request.put({ url: '/saas/stock/in-out-type/update', data })
}

export const deleteInoutType = async (id: number) => {
  return await request.delete({ url: '/saas/stock/in-out-type/delete', params: { id } })
}

export const updateInoutTypeStatus = async (id: number, status: number) => {
  return await request.put({ url: '/saas/stock/in-out-type/update-status', params: { id, status } })
}

// ============ 销售单 ============

export interface StockSaleItemVO {
  id?: number
  orderId?: number
  productId: number
  productName?: string
  productModel?: string
  productUnit?: string
  /** 产品是否启用 SN 管理：出库弹窗据此决定这一行要不要扫码 */
  productEnableSn?: boolean
  batchNo?: string
  quantity: number
  price?: number
  amount?: number
  /** 赠品：金额记 0，但照样扣库存 */
  gift?: boolean
  /** 该行已出库的 SN（仅详情返回） */
  snCodes?: string[]
  remark?: string
}

export interface StockSaleVO {
  id: number
  orderNo: string
  customerId?: number
  customerName?: string
  receiveAddress?: string
  warehouseId: number
  warehouseName?: string
  /** 1 草稿 2 待出库 3 已出库 4 已作废 */
  status: number
  statusLabel?: string
  salesmanId?: number
  salesmanName?: string
  orderTime?: string
  outTime?: string
  itemCount?: number
  totalQty?: number
  totalAmount?: number
  discountAmount?: number
  actualAmount?: number
  cancelReason?: string
  remark?: string
  createTime?: string
  items?: StockSaleItemVO[]
}

/** 保存销售单：金额由后端算，这里只传单价与优惠 */
export interface StockSaleSaveReq {
  id?: number
  customerId: number
  receiveAddress?: string
  warehouseId: number
  salesmanId?: number
  orderTime?: string
  discountAmount?: number
  remark?: string
  items: {
    productId: number
    batchNo?: string
    quantity: number
    price?: number
    gift?: boolean
    remark?: string
  }[]
}

export const STOCK_SALE_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '草稿', type: 'info' },
  2: { label: '待出库', type: 'warning' },
  3: { label: '已出库', type: 'success' },
  4: { label: '已作废', type: 'info' }
}

export const getStockSalePage = async (params: any) => {
  return await request.get({ url: '/saas/stock/sale/page', params })
}

export const getStockSale = async (id: number) => {
  return await request.get({ url: '/saas/stock/sale/get', params: { id } })
}

export const createStockSale = async (data: StockSaleSaveReq) => {
  return await request.post({ url: '/saas/stock/sale/create', data })
}

export const updateStockSale = async (data: StockSaleSaveReq) => {
  return await request.put({ url: '/saas/stock/sale/update', data })
}

export const submitStockSale = async (id: number) => {
  return await request.put({ url: '/saas/stock/sale/submit', params: { id } })
}

/** 出库：snItems 只对有 SN 管理的行有意义，其它行不传 */
export const shipStockSale = async (id: number, snItems?: StockSnShipItem[]) => {
  return await request.put({ url: '/saas/stock/sale/ship', params: { id }, data: snItems || [] })
}

export const cancelStockSale = async (id: number, reason?: string) => {
  return await request.put({ url: '/saas/stock/sale/cancel', params: { id, reason } })
}

// ============ 项目出货单 ============

/** 出库/出货时某一行的 SN 扫码结果 */
export interface StockSnShipItem {
  itemId: number
  snCodes: string[]
}

export interface StockProjectOutItemVO {
  id?: number
  outId?: number
  productId: number
  productName?: string
  productModel?: string
  productUnit?: string
  productEnableSn?: boolean
  batchNo?: string
  quantity: number
  /** 成本价快照：出货那一刻的加权成本，草稿为 0 */
  costPrice?: number
  amount?: number
  stageName?: string
  snCodes?: string[]
  remark?: string
}

export interface StockProjectOutVO {
  id: number
  outNo: string
  projectId: number
  projectName?: string
  warehouseId: number
  warehouseName?: string
  receiverName?: string
  /** 1 草稿 2 待出货 3 已出货 */
  status: number
  statusLabel?: string
  outTime?: string
  itemCount?: number
  totalQty?: number
  totalCostAmount?: number
  remark?: string
  createTime?: string
  items?: StockProjectOutItemVO[]
  /** 按施工阶段汇总的成本（仅详情返回） */
  stageCosts?: { stageName: string; quantity: number; amount: number }[]
}

export interface StockProjectOutSaveReq {
  id?: number
  projectId: number
  warehouseId: number
  receiverName?: string
  remark?: string
  items: {
    productId: number
    batchNo?: string
    quantity: number
    stageName?: string
    remark?: string
  }[]
}

export const STOCK_PROJECT_OUT_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '草稿', type: 'info' },
  2: { label: '待出货', type: 'warning' },
  3: { label: '已出货', type: 'success' }
}

export const getProjectOutPage = async (params: any) => {
  return await request.get({ url: '/saas/stock/project-out/page', params })
}

export const getProjectOut = async (id: number) => {
  return await request.get({ url: '/saas/stock/project-out/get', params: { id } })
}

export const createProjectOut = async (data: StockProjectOutSaveReq) => {
  return await request.post({ url: '/saas/stock/project-out/create', data })
}

export const updateProjectOut = async (data: StockProjectOutSaveReq) => {
  return await request.put({ url: '/saas/stock/project-out/update', data })
}

export const submitProjectOut = async (id: number) => {
  return await request.put({ url: '/saas/stock/project-out/submit', params: { id } })
}

export const shipProjectOut = async (id: number, snItems?: StockSnShipItem[]) => {
  return await request.put({ url: '/saas/stock/project-out/ship', params: { id }, data: snItems || [] })
}

export const deleteProjectOut = async (id: number) => {
  return await request.delete({ url: '/saas/stock/project-out/delete', params: { id } })
}

// ============ SN 台账 ============

export interface StockSnVO {
  id: number
  productId: number
  productName?: string
  productModel?: string
  snCode: string
  warehouseId?: number
  warehouseName?: string
  batchNo?: string
  /** 1 在库 2 已出库 3 已退回 4 已报废 */
  status: number
  statusLabel?: string
  inBizNo?: string
  inTime?: string
  outBizNo?: string
  outType?: number
  outTypeLabel?: string
  outTime?: string
  customerId?: number
  customerName?: string
  projectId?: number
  projectName?: string
  remark?: string
  createTime?: string
}

export interface StockSnTraceVO {
  sn: StockSnVO
  nodes: { title: string; time: string; bizNo?: string; detail?: string }[]
}

export const STOCK_SN_STATUS: Record<number, { label: string; type: TagType }> = {
  1: { label: '在库', type: 'success' },
  2: { label: '已出库', type: 'primary' },
  3: { label: '已退回', type: 'warning' },
  4: { label: '已报废', type: 'danger' }
}

export const STOCK_SN_OUT_TYPE: Record<number, string> = {
  1: '销售出库',
  2: '项目出货',
  3: '其他出库'
}

export const getStockSnPage = async (params: any) => {
  return await request.get({ url: '/saas/stock/sn/page', params })
}

export const traceStockSn = async (snCode: string) => {
  return await request.get({ url: '/saas/stock/sn/trace', params: { snCode } })
}

/** SN 扫码入库：SN 个数必须等于入库数量，且产品必须启用 SN 管理 */
export const inboundStockSn = async (data: {
  productId: number
  warehouseId: number
  batchNo?: string
  quantity: number
  costPrice?: number
  bizNo?: string
  remark?: string
  snCodes: string[]
}) => {
  return await request.post({ url: '/saas/stock/sn/inbound', data })
}
