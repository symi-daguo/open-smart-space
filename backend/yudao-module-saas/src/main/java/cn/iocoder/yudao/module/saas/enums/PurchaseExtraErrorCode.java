/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 采购管理增量板块错误码（号段 1_110_005_xxx）
 *
 * 号段确认：写入前 grep 过全仓库（java + sql + ts），
 * 1_110_001（客户批量导入）/ 1_110_002 / 1_110_003（盘点、出入库类型）已占用，
 * 1_110_005 全段为空。采购单老板块用的是 1_100_007（见 purchase/PurchaseErrorCode），
 * 与本文件互不覆盖。
 *
 * 子段划分（并行开发时各改各的段，不会互相冲突）：
 *   000-019 要货单
 *   100-119 备货单
 *   200-219 批次
 *   300-319 采购合同
 *   400-419 审批留痕 / 通用
 */
public interface PurchaseExtraErrorCode {

    // ==================== 要货单 1_110_005_0xx ====================
    ErrorCode REQUISITION_NOT_EXISTS = new ErrorCode(1_110_005_000, "要货单不存在");

    ErrorCode REQUISITION_ITEM_EMPTY = new ErrorCode(1_110_005_001, "要货单至少要有一行明细");

    /**
     * 状态不允许：{}1 = 当前状态文案，{}2 = 想做的动作
     * 写法与盘点单一致：说清「现在是什么状态、该做什么」，
     * 比「操作被拒绝」更能让现场的人知道下一步找谁。
     */
    ErrorCode REQUISITION_STATUS_FORBIDDEN = new ErrorCode(1_110_005_002,
            "要货单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode REQUISITION_NO_CONFLICT = new ErrorCode(1_110_005_003,
            "要货单号生成冲突（同时有人在建要货单），请稍后重试");

    ErrorCode REQUISITION_PROJECT_NOT_EXISTS = new ErrorCode(1_110_005_004, "要货单关联的项目不存在");

    ErrorCode REQUISITION_SUPPLIER_REQUIRED = new ErrorCode(1_110_005_005,
            "要货单还没有指定供应商，无法转采购单。请先在要货单上选择供应商（或让采购员在生成的采购单里补）");

    ErrorCode REQUISITION_SUPPLIER_NOT_EXISTS = new ErrorCode(1_110_005_006, "要货单关联的供应商不存在或已停用");

    ErrorCode REQUISITION_PRODUCT_INVALID = new ErrorCode(1_110_005_007, "要货明细里的产品不存在或已停用：{}");

    ErrorCode REQUISITION_QUANTITY_INVALID = new ErrorCode(1_110_005_008, "要货数量必须大于 0");

    ErrorCode REQUISITION_PRICE_INVALID = new ErrorCode(1_110_005_009, "期望单价不能为负数");

    ErrorCode REQUISITION_UPDATE_FORBIDDEN = new ErrorCode(1_110_005_010,
            "只有草稿或已驳回的要货单可以修改，当前状态：{}");

    ErrorCode REQUISITION_DELETE_FORBIDDEN = new ErrorCode(1_110_005_011,
            "只有草稿或已驳回的要货单可以删除，当前状态：{}");

    ErrorCode REQUISITION_STATUS_CHANGED = new ErrorCode(1_110_005_012,
            "要货单状态已被其他人变更（当前：{}），请刷新后重试");

    ErrorCode REQUISITION_CONVERT_FAILED = new ErrorCode(1_110_005_013,
            "要货单转采购单失败：{}");

    ErrorCode REQUISITION_DEPT_NO_PERMISSION = new ErrorCode(1_110_005_014, "无权查看其他门店的要货单");

    // ==================== 备货单 1_110_005_1xx ====================
    ErrorCode STOCK_PREP_NOT_EXISTS = new ErrorCode(1_110_005_100, "备货单不存在");

    ErrorCode STOCK_PREP_ITEM_EMPTY = new ErrorCode(1_110_005_101, "备货单至少要有一行明细");

    ErrorCode STOCK_PREP_STATUS_FORBIDDEN = new ErrorCode(1_110_005_102,
            "备货单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode STOCK_PREP_NO_CONFLICT = new ErrorCode(1_110_005_103,
            "备货单号生成冲突（同时有人在建备货单），请稍后重试");

    ErrorCode STOCK_PREP_WAREHOUSE_REQUIRED = new ErrorCode(1_110_005_104,
            "备货单没有指定仓库，无法入库。库存按仓库分行，没有仓库就没有库存行");

    ErrorCode STOCK_PREP_QTY_INVALID = new ErrorCode(1_110_005_105, "备货数量必须大于 0");

    /**
     * 开了批次管理的产品，入库必须给批次号
     * 不拦的后果：同产品的两批货在库存里合成一行，有效期再也追不回来，
     * 而 prd_product.enable_batch 就成了一个没有任何作用的开关。
     */
    ErrorCode STOCK_PREP_BATCH_REQUIRED = new ErrorCode(1_110_005_106,
            "产品「{}」启用了批次管理，入库前必须填写批次号");

    ErrorCode STOCK_PREP_COST_NEGATIVE = new ErrorCode(1_110_005_107, "入库成本价不能为负数");

    ErrorCode STOCK_PREP_NOTHING_TO_INSTOCK = new ErrorCode(1_110_005_108,
            "备货单没有待入库的明细（计划数量已全部入库），无需重复入库");

    ErrorCode STOCK_PREP_UPDATE_FORBIDDEN = new ErrorCode(1_110_005_109,
            "只有草稿的备货单可以修改，当前状态：{}");

    ErrorCode STOCK_PREP_DELETE_FORBIDDEN = new ErrorCode(1_110_005_110,
            "只有草稿的备货单可以删除，当前状态：{}");

    ErrorCode STOCK_PREP_PRODUCT_INVALID = new ErrorCode(1_110_005_111, "备货明细里的产品不存在或已停用：{}");

    ErrorCode STOCK_PREP_STATUS_CHANGED = new ErrorCode(1_110_005_112,
            "备货单状态已被其他人变更（当前：{}），请刷新后重试");

    ErrorCode STOCK_PREP_DEPT_NO_PERMISSION = new ErrorCode(1_110_005_113, "无权查看其他门店的备货单");

    // ==================== 批次 1_110_005_2xx ====================
    ErrorCode BATCH_NOT_EXISTS = new ErrorCode(1_110_005_200, "批次不存在：{}");

    ErrorCode BATCH_NO_REQUIRED = new ErrorCode(1_110_005_201, "批次号不能为空");

    ErrorCode BATCH_NO_DUPLICATE = new ErrorCode(1_110_005_202,
            "产品「{}」已存在批次「{}」，请直接在该批次上入库，或换一个批次号");

    ErrorCode BATCH_QTY_INVALID = new ErrorCode(1_110_005_203, "批次数量必须大于 0");

    ErrorCode BATCH_PRODUCT_INVALID = new ErrorCode(1_110_005_204, "批次关联的产品不存在或已停用：{}");

    ErrorCode BATCH_PRODUCT_NOT_BATCH_ENABLED = new ErrorCode(1_110_005_205,
            "产品「{}」没有启用批次管理，无需登记批次。请先在产品资料里打开「批次管理」");

    ErrorCode BATCH_NOT_ENOUGH = new ErrorCode(1_110_005_206,
            "批次「{}」可用数量不足：可用 {}，本次需要 {}");

    ErrorCode BATCH_OUTBOUND_BATCH_REQUIRED = new ErrorCode(1_110_005_207,
            "产品「{}」启用了批次管理，出库必须逐批次指定扣减数量");

    ErrorCode BATCH_EXPIRE_BEFORE_PRODUCE = new ErrorCode(1_110_005_208,
            "有效期不能早于生产日期");

    // ==================== 采购合同 1_110_005_3xx ====================
    ErrorCode CONTRACT_NOT_EXISTS = new ErrorCode(1_110_005_300, "采购合同不存在");

    ErrorCode CONTRACT_NO_CONFLICT = new ErrorCode(1_110_005_301,
            "合同号生成冲突（同时有人在建合同），请稍后重试");

    ErrorCode CONTRACT_STATUS_FORBIDDEN = new ErrorCode(1_110_005_302,
            "采购合同当前状态为「{}」，不能{}");

    ErrorCode CONTRACT_AMOUNT_INVALID = new ErrorCode(1_110_005_303, "合同金额必须大于 0");

    /**
     * 合同额度超限
     * {}1 合同号、{}2 合同金额、{}3 已占用、{}4 本次新增、{}5 超出多少 ——
     * 五个数字都要给，否则采购员只知道「超了」，不知道是超了一点还是超了一个量级。
     */
    ErrorCode CONTRACT_AMOUNT_EXCEED = new ErrorCode(1_110_005_304,
            "合同「{}」额度不足：合同金额 {}，已占用 {}，本次 {}，超出 {}。请追加合同金额或改挂其他合同");

    ErrorCode CONTRACT_ORDER_NOT_EXISTS = new ErrorCode(1_110_005_305, "采购单不存在：{}");

    ErrorCode CONTRACT_ORDER_ALREADY_BOUND = new ErrorCode(1_110_005_306,
            "采购单「{}」已关联其他合同，请先解绑再挂到本合同");

    ErrorCode CONTRACT_ORDER_CANCELLED = new ErrorCode(1_110_005_307,
            "采购单「{}」已取消，不能关联合同");

    ErrorCode CONTRACT_AMOUNT_BELOW_USED = new ErrorCode(1_110_005_308,
            "合同金额不能小于已占用金额 {}，否则已关联的采购单会瞬间超额");

    ErrorCode CONTRACT_UPDATE_FORBIDDEN = new ErrorCode(1_110_005_309,
            "只有草稿状态的合同可以修改，当前状态：{}。金额请走「变更金额」并留痕");

    ErrorCode CONTRACT_DELETE_FORBIDDEN = new ErrorCode(1_110_005_310,
            "只有草稿状态且未关联采购单的合同可以删除，当前状态：{}");

    ErrorCode CONTRACT_ORDER_NOT_IN_CONTRACT = new ErrorCode(1_110_005_311,
            "采购单「{}」不在本合同下，无法解绑");

    ErrorCode CONTRACT_PERIOD_INVALID = new ErrorCode(1_110_005_312,
            "合同有效期结束日不能早于开始日");

    ErrorCode CONTRACT_DEPT_NO_PERMISSION = new ErrorCode(1_110_005_313, "无权查看其他门店的采购合同");

    // ==================== 审批留痕 / 通用 1_110_005_4xx ====================
    ErrorCode APPROVAL_DOC_TYPE_INVALID = new ErrorCode(1_110_005_400, "不支持的单据类型：{}");

}
