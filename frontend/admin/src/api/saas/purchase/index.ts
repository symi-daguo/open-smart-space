/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/** 采购单状态：1 草稿 2 待审核 3 已审核 4 已入库 5 已取消 */
export const ORDER_STATUS = {
  1: { label: '草稿', type: 'info' as const },
  2: { label: '待审核', type: 'warning' as const },
  3: { label: '已审核', type: 'success' as const },
  4: { label: '已入库', type: 'primary' as const },
  5: { label: '已取消', type: 'info' as const }
}

/** 供应商状态：0 合作中 1 已停用 */
export const SUPPLIER_STATUS = {
  0: { label: '合作中', type: 'success' as const },
  1: { label: '已停用', type: 'info' as const }
}

export interface SupplierVO {
  id?: number
  name: string
  address?: string
  contactName?: string
  contactPhone?: string
  bankAccount?: string
  taxNo?: string
  remark?: string
  status?: number
  createTime?: string
}

export interface PurchaseOrderItemLine {
  id?: number
  /** 前端临时行号，仅用于列表 key */
  uid?: number
  productId: number
  productName?: string
  productModel?: string
  unit?: string
  quantity: number
  price: number
  amount?: number
  receivedQty?: number
  remark?: string
}

export interface PurchaseOrderVO {
  id?: number
  deptId?: number
  orderNo?: string
  supplierId?: number
  supplierName?: string
  warehouseId?: number
  status?: number
  totalAmount?: number
  expectDate?: string
  remark?: string
  itemCount?: number
  createTime?: string
  items?: PurchaseOrderItemLine[]
}

// ==================== 供应商 ====================

export const getSupplierPage = async (params: any) => {
  return await request.get({ url: '/saas/purchase/supplier/page', params })
}

/** 下拉用：只返回合作中的供应商 */
export const getSupplierSimpleList = async () => {
  return await request.get({ url: '/saas/purchase/supplier/list-all-simple' })
}

export const getSupplier = async (id: number) => {
  return await request.get({ url: '/saas/purchase/supplier/get?id=' + id })
}

export const createSupplier = async (data: SupplierVO) => {
  return await request.post({ url: '/saas/purchase/supplier/create', data })
}

export const updateSupplier = async (data: SupplierVO) => {
  return await request.put({ url: '/saas/purchase/supplier/update', data })
}

export const deleteSupplier = async (id: number) => {
  return await request.delete({ url: '/saas/purchase/supplier/delete?id=' + id })
}

/** 停用 / 启用：status 0 合作中 1 已停用 */
export const updateSupplierStatus = async (id: number, status: number) => {
  return await request.put({ url: `/saas/purchase/supplier/update-status?id=${id}&status=${status}` })
}

// ==================== 采购单 ====================

export const getOrderPage = async (params: any) => {
  return await request.get({ url: '/saas/purchase/order/page', params })
}

export const getOrder = async (id: number) => {
  return await request.get({ url: '/saas/purchase/order/get?id=' + id })
}

export const createOrder = async (data: any) => {
  return await request.post({ url: '/saas/purchase/order/create', data })
}

export const updateOrder = async (data: any) => {
  return await request.put({ url: '/saas/purchase/order/update', data })
}

export const deleteOrder = async (id: number) => {
  return await request.delete({ url: '/saas/purchase/order/delete?id=' + id })
}

/** 状态流转，合法性由后端状态机判定 */
export const updateOrderStatus = async (id: number, status: number) => {
  return await request.put({ url: `/saas/purchase/order/update-status?id=${id}&status=${status}` })
}

/** 按状态统计：返回 [{ status, count, amount }]，固定 5 行 */
export const getOrderStatistics = async () => {
  return await request.get({ url: '/saas/purchase/order/statistics' })
}

// ==================== 要货单 ====================

/** 要货单状态：1 草稿 2 待审批 3 已通过 4 已驳回 5 已转采购 */
export const REQUISITION_STATUS = {
  1: { label: '草稿', type: 'info' as const },
  2: { label: '待审批', type: 'warning' as const },
  3: { label: '已通过', type: 'success' as const },
  4: { label: '已驳回', type: 'danger' as const },
  5: { label: '已转采购', type: 'primary' as const }
}
export interface RequisitionItemLine {
  id?: number
  uid?: number
  productId: number
  productName?: string
  productModel?: string
  unit?: string
  quantity: number
  expectPrice: number
  amount?: number
  remark?: string
}
export interface RequisitionVO {
  id?: number
  deptId?: number
  reqNo?: string
  projectId?: number
  projectName?: string
  supplierId?: number
  supplierName?: string
  requireDate?: string
  applicantId?: number
  applicantName?: string
  status?: number
  statusLabel?: string
  approverId?: number
  approverName?: string
  approveTime?: string
  approveOpinion?: string
  convertedOrderNo?: string
  convertedTime?: string
  itemCount?: number
  totalAmount?: number
  remark?: string
  createTime?: string
  items?: RequisitionItemLine[]
  logs?: ApprovalLogVO[]
}
export interface ApprovalLogVO {
  id?: number
  docType?: number
  docNo?: string
  action?: number
  actionLabel?: string
  operatorName?: string
  opinion?: string
  amountBefore?: number
  amountAfter?: number
  createTime?: string
}
export const getRequisitionPage = async (params: any) => {
  return await request.get({ url: '/saas/purchase/requisition/page', params })
}
export const getRequisition = async (id: number) => {
  return await request.get({ url: '/saas/purchase/requisition/get?id=' + id })
}
export const createRequisition = async (data: any) => {
  return await request.post({ url: '/saas/purchase/requisition/create', data })
}
export const updateRequisition = async (data: any) => {
  return await request.put({ url: '/saas/purchase/requisition/update', data })
}
export const deleteRequisition = async (id: number) => {
  return await request.delete({ url: '/saas/purchase/requisition/delete?id=' + id })
}
export const submitRequisition = async (id: number) => {
  return await request.put({ url: `/saas/purchase/requisition/submit?id=${id}` })
}

/** 审批通过，opinion 为审批意见（可空） */
export const approveRequisition = async (id: number, opinion?: string) => {
  const q = opinion ? `&opinion=${encodeURIComponent(opinion)}` : ''
  return await request.put({ url: `/saas/purchase/requisition/approve?id=${id}${q}` })
}

/** 驳回，opinion 为驳回原因（后端必填） */
export const rejectRequisition = async (id: number, opinion: string) => {
  return await request.put({ url: `/saas/purchase/requisition/reject?id=${id}&opinion=${encodeURIComponent(opinion)}` })
}

/** 转采购单：返回生成的采购单编号 */
export const convertRequisition = async (id: number) => {
  return await request.put({ url: `/saas/purchase/requisition/convert?id=${id}` })
}
// ==================== 备货单 ====================

/** 备货单状态：1 草稿 2 备货中 3 已入库 4 已作废 */
export const PREP_STATUS = {
  1: { label: '草稿', type: 'info' as const },
  2: { label: '备货中', type: 'warning' as const },
  3: { label: '已入库', type: 'success' as const },
  4: { label: '已作废', type: 'info' as const }
}
export interface PrepItemLine {
  id?: number
  uid?: number
  productId: number
  productName?: string
  productModel?: string
  unit?: string
  prepQty: number
  receivedQty?: number
  batchNo?: string
  costPrice?: number
  remark?: string
}
export interface PrepVO {
  id?: number
  prepNo?: string
  deptId?: number
  warehouseId?: number
  warehouseName?: string
  status?: number
  statusLabel?: string
  applicantId?: number
  applicantName?: string
  instockTime?: string
  itemCount?: number
  prepQtyTotal?: number
  receivedQtyTotal?: number
  totalAmount?: number
  remark?: string
  createTime?: string
  items?: PrepItemLine[]
}
export const getPrepPage = async (params: any) => {
  return await request.get({ url: '/saas/purchase/prep/page', params })
}
export const getPrep = async (id: number) => {
  return await request.get({ url: '/saas/purchase/prep/get?id=' + id })
}
export const createPrep = async (data: any) => {
  return await request.post({ url: '/saas/purchase/prep/create', data })
}
export const updatePrep = async (data: any) => {
  return await request.put({ url: '/saas/purchase/prep/update', data })
}
export const deletePrep = async (id: number) => {
  return await request.delete({ url: '/saas/purchase/prep/delete?id=' + id })
}
export const startPrep = async (id: number) => {
  return await request.put({ url: `/saas/purchase/prep/start?id=${id}` })
}

/** 备货入库：按明细逐行写库存与流水，入库后不可作废 */
export const instockPrep = async (id: number) => {
  return await request.put({ url: `/saas/purchase/prep/instock?id=${id}` })
}
export const cancelPrep = async (id: number, reason?: string) => {
  const q = reason ? `&reason=${encodeURIComponent(reason)}` : ''
  return await request.put({ url: `/saas/purchase/prep/cancel?id=${id}${q}` })
}
// ==================== 批次 ====================
export interface BatchVO {
  id?: number
  productId: number
  productName?: string
  productModel?: string
  unit?: string
  batchNo: string
  produceDate?: string
  expireDate?: string
  quantity?: number
  costPrice?: number
  amount?: number
  supplierId?: number
  supplierName?: string
  sourceNo?: string
  daysToExpire?: number
  expired?: boolean
  remark?: string
  updateTime?: string
}
export const getBatchPage = async (params: any) => {
  return await request.get({ url: '/saas/purchase/batch/page', params })
}
export const registerBatch = async (data: any) => {
  return await request.post({ url: '/saas/purchase/batch/register', data })
}

/** FEFO 建议：按有效期升序给出建议扣减清单（只算不写） */
export const getFefoSuggest = async (warehouseId: number, productId: number, quantity: number) => {
  return await request.get({
    url: '/saas/purchase/batch/fefo-suggest',
    params: { warehouseId, productId, quantity }
  })
}

/** 按批次出库：items = [{ batchNo, quantity }] */
export const outboundByBatch = async (data: any) => {
  return await request.post({ url: '/saas/purchase/batch/outbound', data })
}

/** 批次与库存一致性校验 */
export const checkBatchConsistency = async () => {
  return await request.get({ url: '/saas/purchase/batch/check-consistency' })
}
// ==================== 采购合同 ====================

/** 合同状态：1 草稿 2 生效 3 已完结 4 已终止 */
export const CONTRACT_STATUS = {
  1: { label: '草稿', type: 'info' as const },
  2: { label: '生效', type: 'success' as const },
  3: { label: '已完结', type: 'primary' as const },
  4: { label: '已终止', type: 'danger' as const }
}
export interface ContractVO {
  id?: number
  contractNo?: string
  deptId?: number
  supplierId?: number
  supplierName?: string
  amount?: number
  usedAmount?: number
  remainAmount?: number
  signDate?: string
  validFrom?: string
  validTo?: string
  attachmentUrl?: string
  status?: number
  statusLabel?: string
  remark?: string
  createTime?: string
  orders?: { id: number; orderNo: string; totalAmount: number; status: number }[]
  logs?: ApprovalLogVO[]
}
export const getContractPage = async (params: any) => {
  return await request.get({ url: '/saas/purchase/contract/page', params })
}
export const getContract = async (id: number) => {
  return await request.get({ url: '/saas/purchase/contract/get?id=' + id })
}
export const createContract = async (data: any) => {
  return await request.post({ url: '/saas/purchase/contract/create', data })
}
export const updateContract = async (data: any) => {
  return await request.put({ url: '/saas/purchase/contract/update', data })
}
export const deleteContract = async (id: number) => {
  return await request.delete({ url: '/saas/purchase/contract/delete?id=' + id })
}
export const effectContract = async (id: number) => {
  return await request.put({ url: `/saas/purchase/contract/effect?id=${id}` })
}
export const finishContract = async (id: number) => {
  return await request.put({ url: `/saas/purchase/contract/finish?id=${id}` })
}
export const terminateContract = async (id: number, reason?: string) => {
  const q = reason ? `&reason=${encodeURIComponent(reason)}` : ''
  return await request.put({ url: `/saas/purchase/contract/terminate?id=${id}${q}` })
}

/** 变更合同金额：新额度不得低于已占用 */
export const changeContractAmount = async (id: number, amount: number, reason?: string) => {
  const q = reason ? `&reason=${encodeURIComponent(reason)}` : ''
  return await request.put({ url: `/saas/purchase/contract/change-amount?id=${id}&amount=${amount}${q}` })
}
export const linkContractOrder = async (id: number, orderId: number) => {
  return await request.put({ url: `/saas/purchase/contract/link-order?id=${id}&orderId=${orderId}` })
}
export const unlinkContractOrder = async (id: number, orderId: number) => {
  return await request.put({ url: `/saas/purchase/contract/unlink-order?id=${id}&orderId=${orderId}` })
}
