/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import request from '@/config/axios'

/**
 * 雪花 id 一律用 string
 *
 * 后端把 Long 序列化成字符串（yudao 的 NumberSerializer），因为 19 位雪花 id
 * 超过 JS 的安全整数（2^53）。这里声明成 number 不会报错，但运行时拿到的是字符串，
 * 一旦被 Number() 转一次就丢精度，编辑/删除就会带上一个错的 id。
 */
export interface ProductVO {
  id?: string
  name: string
  model?: string
  barcode?: string
  categoryId?: string
  categoryName?: string
  brandId?: string
  brandName?: string
  unit?: string
  marketPrice: number
  costPrice: number
  minRetailPrice?: number
  levelBasePrice?: number
  installFee?: number
  debugFee?: number
  enableSn?: boolean
  enableBatch?: boolean
  showOnMap?: boolean
  allowDiscount?: boolean
  countSurcharge?: boolean
  imageUrl?: string
  cadIcon?: string
  /**
   * 点位图标（prd_point_icon.id）
   *
   * cadIcon 是历史字段（散落的图片地址）；新逻辑统一改成「从图标库选一个」，
   * 这样方案设计器才能按 icon_key 认图标。
   */
  pointIconId?: string
  /** 以下三个是后端联表回填的只读字段，保存时不用带 */
  pointIconKey?: string
  pointIconUrl?: string
  pointIconType?: number
  intro?: string
  baseParam?: string
  wiringPlan?: string
  status?: number
  isCommon?: boolean
  isPackage?: boolean
  multiAttr?: boolean
  /**
   * 可见范围：1 私有（仅本公司可见） 2 公开（下发给所有代理商）
   *
   * 只有平台租户能设成 2；其他租户提交任何值后端都会强制回 1，
   * 所以普通商户照常提交 scope 不会误把自己的产品塞进公共库。
   */
  scope?: number
  /** 可见范围名称，后端联表回填的只读字段，保存时不用带 */
  scopeName?: string
  /** 照明默认参数：光通量 lm（可空，空 = 产品未填） */
  lightFluxLm?: number | null
  /** 照明默认参数：功率 W（可空） */
  powerW?: number | null
  /** 照明默认参数：光束角 °（可空） */
  beamAngleDeg?: number | null
  /** 照明默认参数：色温 K（可空） */
  colorTempK?: number | null
  /** 所属产品系列 */
  seriesId?: string
  seriesName?: string
  pinyin?: string
  pinyinAbbr?: string
  specs?: ProductSpecVO[]
  specCount?: number
  bundleItems?: ProductBundleItemVO[]
  bundleItemCount?: number
  bundlePrice?: number
  createTime?: string
}

export interface ProductSpecVO {
  id?: string
  specName: string
  specValue?: string
  unit?: string
  sort?: number
}

export interface ProductBundleItemVO {
  id?: string
  itemProductId: string
  itemName?: string
  itemModel?: string
  itemImageUrl?: string
  itemStatus?: number
  quantity: number
  discountRate?: number
  itemMarketPrice?: number
  subtotal?: number
  sort?: number
}

export interface ProductSeriesVO {
  id?: string
  parentId?: string
  name: string
  sort?: number
  status?: number
  remark?: string
  productCount?: number
}

export interface ProductBulkPriceReqVO {
  ids?: string[]
  keyword?: string
  categoryId?: string
  brandId?: string
  seriesId?: string
  status?: number
  priceField: 'marketPrice' | 'minRetailPrice' | 'levelBasePrice' | 'costPrice'
  mode: 'fixed' | 'percent' | 'delta'
  value: number
  remark?: string
}

export interface ProductBulkPriceRespVO {
  preview: boolean
  batchId?: string
  total: number
  validCount: number
  blockedCount: number
  appliedCount: number
  rows: {
    productId: string
    productName: string
    model?: string
    priceField: string
    oldValue?: number
    newValue?: number
    valid: boolean
    reason?: string
  }[]
}

export const getProductPage = async (params: any) => {
  return await request.get({ url: '/saas/product/page', params })
}

export const getProduct = async (id: string) => {
  return await request.get({ url: '/saas/product/get?id=' + id })
}

/**
 * 选品用的产品列表（只返回有效产品，且**不含成本价**）
 *
 * 必须带上 keyword 或接受默认的 200 条上限：产品库有 1.2 万条 SKU，
 * 全量拉一次首屏就能把浏览器卡住。
 */
export const getProductSimpleList = async (params?: { keyword?: string; limit?: number }) => {
  return await request.get({ url: '/saas/product/list-all-simple', params })
}

export const createProduct = async (data: ProductVO) => {
  return await request.post({ url: '/saas/product/create', data })
}

export const updateProduct = async (data: ProductVO) => {
  return await request.put({ url: '/saas/product/update', data })
}

export const deleteProduct = async (id: string) => {
  return await request.delete({ url: '/saas/product/delete?id=' + id })
}

export const deleteProductList = async (ids: string[]) => {
  return await request.delete({ url: '/saas/product/delete-list?ids=' + ids.join(',') })
}

// 主数据下拉
export const getBrandList = async () => {
  return await request.get({ url: '/saas/product/brand-list' })
}

export const getCategoryList = async () => {
  return await request.get({ url: '/saas/product/category-list' })
}

// ==================== 系列 / 规格 / 套餐 / 批量改价 ====================

export const getSeriesList = async () => {
  return await request.get({ url: '/saas/product/series/list' })
}

export const createSeries = async (data: ProductSeriesVO) => {
  return await request.post({ url: '/saas/product/series/create', data })
}

export const updateSeries = async (data: ProductSeriesVO) => {
  return await request.put({ url: '/saas/product/series/update', data })
}

export const deleteSeries = async (id: string) => {
  return await request.delete({ url: '/saas/product/series/delete?id=' + id })
}

export const getProductSpecs = async (productId: string) => {
  return await request.get({ url: '/saas/product/spec/list?productId=' + productId })
}

export const getProductBundle = async (productId: string) => {
  return await request.get({ url: '/saas/product/bundle/list?productId=' + productId })
}

export const previewBulkPrice = async (data: ProductBulkPriceReqVO): Promise<ProductBulkPriceRespVO> => {
  return await request.post({ url: '/saas/product/bulk-price/preview', data })
}

export const applyBulkPrice = async (data: ProductBulkPriceReqVO): Promise<ProductBulkPriceRespVO> => {
  return await request.post({ url: '/saas/product/bulk-price/apply', data })
}

export const getProductPriceLogs = async (params?: { productId?: string; limit?: number }) => {
  return await request.get({ url: '/saas/product/price-log/list', params })
}

// ==================== 批量导入 ====================

export interface ProductImportPrecheckVO {
  /** 文件里的数据行数（含被合并掉的重复行） */
  totalRows: number
  /** 可导入条数（合并后按产品计） */
  validRows: number
  invalidRows: number
  errorCount: number
  /** 勾了「合并重复行」时因此减少的行数，未勾选恒为 0 */
  mergedRows?: number
  recognizedColumns: string[]
  unrecognizedColumns: string[]
  errors: { row: number; field: string; value: string; reason: string }[]
  sampleRows: Record<string, any>[]
  tips: string[]
}

export interface ProductImportResultVO {
  inserted: number
  updated: number
  skipped: number
  failed: number
  /** 勾了「合并重复行」时因此减少的行数 */
  mergedRows?: number
  failedDetails: { row: number; reason: string }[]
  batchCount: number
  failedBatches: number[]
  costMs: number
  tips: string[]
}

export const downloadProductImportTemplate = async () => {
  // 后端返回 CSV blob，拦截器对 blob 直接返回数据本身
  return await request.download({ url: '/saas/product/import/template' })
}

/**
 * 导入预检
 *
 * @param mergeDuplicateRows 合并重复行（同条码/型号/名称的多行合成一条，图片取并集）。
 *   默认 false —— 一个产品一行的文件完全不受影响。
 */
export const precheckProductImport = async (file: File, mergeDuplicateRows = false) => {
  const formData = new FormData()
  formData.append('file', file)
  const res: any = await request.upload({
    url: '/saas/product/import/precheck',
    data: formData,
    params: { mergeDuplicateRows }
  })
  return res.data as ProductImportPrecheckVO
}

export const executeProductImport = async (
  file: File,
  updateExisting = true,
  mergeDuplicateRows = false
) => {
  const formData = new FormData()
  formData.append('file', file)
  const res: any = await request.upload({
    url: '/saas/product/import/execute',
    data: formData,
    params: { updateExisting, mergeDuplicateRows }
  })
  return res.data as ProductImportResultVO
}

/**
 * 导出产品库（CSV，UTF-8 带 BOM）
 *
 * params 传列表页的筛选条件（name/model/barcode/categoryId/brandId/status/scope），
 * 后端按同样条件筛选，导出的是「当前筛选结果」而不是全库。
 */
export const exportProduct = async (params?: any) => {
  return await request.download({ url: '/saas/product/export', params })
}

// ==================== 价格等级 ====================

export interface PriceLevelVO {
  id?: string
  name: string
  /** 租户内唯一，后端统一转大写 */
  code: string
  /** 折扣率 0.01~1.00，0.85 表示八五折（不是 85） */
  discountRate: number
  isDefault?: boolean
  sort?: number
  /** 0 启用 1 停用 */
  status?: number
  statusLabel?: string
  remark?: string
  createTime?: string
}

/** 产品 × 等级的价格行：autoPrice 自动算，overridePrice 手工覆盖（空 = 自动） */
export interface ProductLevelPriceVO {
  priceLevelId: string
  levelName: string
  levelCode: string
  discountRate?: number
  isDefault?: boolean
  levelStatus?: number
  autoPrice?: number
  overridePrice?: number
  finalPrice?: number
  overridden?: boolean
}

/** 取价结果：ruleName 直接展示给销售看（如「客户专属价」） */
export interface ResolvedPriceVO {
  productId: string
  productName?: string
  customerId?: string
  customerName?: string
  price?: number
  ruleCode?: string
  ruleName?: string
  priceLevelId?: string
  priceLevelName?: string
  discountRate?: number
  override?: boolean
  minRetailPrice?: number
  belowMinRetail?: boolean
  customerPriceLevelId?: string
}

export const getPriceLevelPage = async (params: any) => {
  return await request.get({ url: '/saas/product/price-level/page', params })
}

/** 下拉用：只返回启用中的等级 */
export const getPriceLevelSimpleList = async () => {
  return await request.get({ url: '/saas/product/price-level/list-all-simple' })
}

export const getPriceLevel = async (id: string) => {
  return await request.get({ url: '/saas/product/price-level/get?id=' + id })
}

export const createPriceLevel = async (data: PriceLevelVO) => {
  return await request.post({ url: '/saas/product/price-level/create', data })
}

export const updatePriceLevel = async (data: PriceLevelVO) => {
  return await request.put({ url: '/saas/product/price-level/update', data })
}

export const deletePriceLevel = async (id: string) => {
  return await request.delete({ url: '/saas/product/price-level/delete?id=' + id })
}

export const updatePriceLevelStatus = async (id: string, status: number) => {
  return await request.put({ url: `/saas/product/price-level/update-status?id=${id}&status=${status}` })
}

/** 某产品在各等级下的自动价 / 覆盖价 / 最终价 */
export const getProductLevelPrices = async (productId: string) => {
  return await request.get({ url: '/saas/product/price-level/product-prices?productId=' + productId })
}

/**
 * 维护产品的等级覆盖价
 *
 * 只提交改动过的行：price 传 null 表示「清除覆盖，回到按折扣自动算」。
 * 全量提交会把无权限等级上的覆盖价当成没填删掉。
 */
export const saveProductLevelPrices = async (
  productId: string,
  items: { priceLevelId: string; price: number | null }[]
) => {
  return await request.put({
    url: '/saas/product/price-level/product-prices',
    data: { productId, items }
  })
}

/** 报价取价：customerId 可空，空则只按产品等级取价 */
export const resolvePrice = async (productId: string, customerId?: string) => {
  return await request.get({
    url: '/saas/product/price-level/resolve-price',
    params: { productId, customerId }
  })
}

// ==================== 客户产品库 ====================

export interface CustomerProductVO {
  id?: string
  customerId?: string
  productId?: string
  productName?: string
  productModel?: string
  productUnit?: string
  marketPrice?: number
  minRetailPrice?: number
  /** 客户专属价，空表示按等级取价 */
  price?: number
  effectivePrice?: number
  effectiveRule?: string
  effectiveRuleName?: string
  recommended?: boolean
  sort?: number
  remark?: string
  /** CUSTOMER 客户专属清单 / COMPANY 公司产品库（回落） */
  source?: string
  createTime?: string
}

export interface CustomerProductPageVO {
  /** true = 该客户还没有专属清单，当前列表来自公司产品库 */
  fallback: boolean
  total: number
  list: CustomerProductVO[]
}

export const getCustomerProductPage = async (params: any): Promise<CustomerProductPageVO> => {
  return await request.get({ url: '/saas/product/customer-store/page', params })
}

/** 可导入的公司产品（scope=2 且不在该客户清单里） */
export const getCompanyProductCandidates = async (params: {
  customerId: string
  keyword?: string
  limit?: number
}) => {
  return await request.get({ url: '/saas/product/customer-store/company-candidates', params })
}

export const createCustomerProduct = async (data: CustomerProductVO) => {
  return await request.post({ url: '/saas/product/customer-store/create', data })
}

export const updateCustomerProduct = async (data: CustomerProductVO) => {
  return await request.put({ url: '/saas/product/customer-store/update', data })
}

export const deleteCustomerProduct = async (id: string) => {
  return await request.delete({ url: '/saas/product/customer-store/delete?id=' + id })
}

export const deleteCustomerProductList = async (ids: string[]) => {
  return await request.delete({ url: '/saas/product/customer-store/delete-list?ids=' + ids.join(',') })
}

/** 从公司产品库批量导入（已在清单里的自动跳过） */
export const importCustomerProducts = async (customerId: string, productIds: string[]) => {
  return await request.post({
    url: '/saas/product/customer-store/import',
    data: { customerId, productIds }
  })
}

// ==================== 公司产品库 ====================

/** 只返回 scope = 2 的产品；成本价不下发 */
export const getCompanyProductPage = async (params: any) => {
  return await request.get({ url: '/saas/product/company-store/page', params })
}

/** 批量设为公开(2) / 私有(1)；转私有时被客户引用会被后端拦截并返回客户名 */
export const updateProductScope = async (ids: string[], scope: number) => {
  return await request.put({ url: '/saas/product/company-store/update-scope', data: { ids, scope } })
}
