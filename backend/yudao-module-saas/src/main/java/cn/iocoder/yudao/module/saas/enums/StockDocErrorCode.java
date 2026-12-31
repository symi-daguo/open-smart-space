/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 库存单据错误码（号段 1_110_007_xxx）
 *
 * 号段来源：写入前 grep 过全仓库（java + sql + ts + vue），
 * 1_110_001 ~ 1_110_006 已被客户导入、采购、库存、盘点、出入库类型等占用，
 * 1_110_007 为空。三张单据各占一个子段，互不重叠：
 *   0xx 销售单 / 1xx 项目出货单 / 2xx SN 台账。
 */
public interface StockDocErrorCode {

    // ==================== 销售单 1_110_007_0xx ====================

    ErrorCode SALE_ORDER_NOT_EXISTS = new ErrorCode(1_110_007_000, "销售单不存在");

    /**
     * 状态不允许：{}1 = 当前状态文案，{}2 = 想做的动作
     * 报「当前状态为已出库，不能修改」比「操作被拒绝」能直接告诉操作人下一步该做什么。
     */
    ErrorCode SALE_ORDER_STATUS_FORBIDDEN = new ErrorCode(1_110_007_001,
            "销售单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode SALE_ORDER_NO_CONFLICT = new ErrorCode(1_110_007_002,
            "销售单号生成冲突（同时有人在建销售单），请稍后重试");

    ErrorCode SALE_ORDER_ITEM_EMPTY = new ErrorCode(1_110_007_003,
            "销售单至少需要一行明细");

    /** 出库失败要指明是哪一行：整单回滚后操作人得知道该改哪一行 */
    ErrorCode SALE_ORDER_OUT_FAILED = new ErrorCode(1_110_007_004,
            "第 {} 行（{}）出库失败：{}。整张单已回滚，库存未变动");

    ErrorCode SALE_ORDER_DISCOUNT_INVALID = new ErrorCode(1_110_007_005,
            "优惠金额不能为负数，且不能超过明细金额合计（合计 {}，优惠 {}）");

    /** 非赠品行单价必须大于 0：0 元成交会真实出库，等于白送 */
    ErrorCode SALE_ORDER_AMOUNT_INVALID = new ErrorCode(1_110_007_006,
            "第 {} 行单价必须大于 0。赠品行请勾选「赠品」，系统会把金额记 0");

    ErrorCode SALE_ORDER_CUSTOMER_NOT_EXISTS = new ErrorCode(1_110_007_007,
            "客户不存在或已删除，请重新选择");

    ErrorCode SALE_ORDER_APPROVED_IMMUTABLE = new ErrorCode(1_110_007_008,
            "销售单已出库，不可修改、不可作废。如需退货请另开退货单");

    /** 与方案的 PLAN_PRICE_BELOW_MIN_RETAIL 同一条规则：卖价低于最低零售价就是亏钱，必须拦 */
    ErrorCode SALE_ORDER_PRICE_BELOW_MIN_RETAIL = new ErrorCode(1_110_007_009,
            "第 {} 行（{}）单价 {} 低于最低零售价 {}，请调整价格。赠送请勾选「赠品」，系统会把金额记 0");

    /** 提交待出库时预占库存失败：整单拒绝，不允许「先放着，出库时再说」 */
    ErrorCode SALE_ORDER_LOCK_FAILED = new ErrorCode(1_110_007_010,
            "第 {} 行（{}）库存预占失败：{}。请补货或减少数量后再提交");

    /** v1.1.2：跨门店销售单直读/直写拦截（锚点为客户所属门店） */
    ErrorCode SALE_ORDER_DEPT_NO_PERMISSION = new ErrorCode(1_110_007_011,
            "无权查看其他门店的销售单");

    // ==================== 项目出货单 1_110_007_1xx ====================

    ErrorCode PROJECT_OUT_NOT_EXISTS = new ErrorCode(1_110_007_100, "项目出货单不存在");

    ErrorCode PROJECT_OUT_STATUS_FORBIDDEN = new ErrorCode(1_110_007_101,
            "项目出货单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode PROJECT_OUT_NO_CONFLICT = new ErrorCode(1_110_007_102,
            "项目出货单号生成冲突（同时有人在建出货单），请稍后重试");

    ErrorCode PROJECT_OUT_ITEM_EMPTY = new ErrorCode(1_110_007_103,
            "项目出货单至少需要一行明细");

    ErrorCode PROJECT_OUT_FAILED = new ErrorCode(1_110_007_104,
            "第 {} 行（{}）出货失败：{}。整张单已回滚，库存未变动");

    ErrorCode PROJECT_OUT_PROJECT_NOT_EXISTS = new ErrorCode(1_110_007_105,
            "项目不存在或已删除，请重新选择");

    /** 提交待出货时预占库存失败：整单拒绝 */
    ErrorCode PROJECT_OUT_LOCK_FAILED = new ErrorCode(1_110_007_106,
            "第 {} 行（{}）库存预占失败：{}。请补货或减少数量后再提交");

    /** v1.1.2：跨门店项目出货单直读/直写拦截（锚点为项目所属门店） */
    ErrorCode PROJECT_OUT_DEPT_NO_PERMISSION = new ErrorCode(1_110_007_112,
            "无权查看其他门店的项目出货单");

    // ==================== SN 台账 1_110_007_2xx ====================

    /**
     * 管 SN 的产品出库时没录 SN
     * {}1 = 行定位文案（如「第 3 行（智能开关）」），{}2 = 应录个数
     */
    ErrorCode SN_REQUIRED = new ErrorCode(1_110_007_200,
            "{}启用了 SN 管理，请录入 {} 个 SN 码");

    ErrorCode SN_COUNT_MISMATCH = new ErrorCode(1_110_007_201,
            "{}的 SN 码个数（{}）与出库数量（{}）不一致");

    ErrorCode SN_INBOUND_COUNT_MISMATCH = new ErrorCode(1_110_007_202,
            "SN 码个数（{}）与入库数量（{}）不一致。管 SN 的产品必须逐个扫码入库");

    ErrorCode SN_NOT_EXISTS = new ErrorCode(1_110_007_203,
            "SN 码 {} 不在台账中（产品/租户不匹配，或从未入库）");

    ErrorCode SN_NOT_IN_STOCK = new ErrorCode(1_110_007_204,
            "SN 码 {} 当前状态为「{}」，不能出库。只有「在库」的 SN 才能出库");

    ErrorCode SN_DUPLICATED = new ErrorCode(1_110_007_205,
            "SN 码 {} 重复提交。同一个 SN 在一张单里只能出现一次");

    ErrorCode SN_ALREADY_EXISTS = new ErrorCode(1_110_007_206,
            "SN 码 {} 已存在（该产品下已有台账）。请核对是否重复扫码");

    ErrorCode SN_PRODUCT_NOT_ENABLED = new ErrorCode(1_110_007_207,
            "产品「{}」未启用 SN 管理，不需要录入 SN 码。请先在产品资料里开启「序列号管理」");

    ErrorCode SN_PRODUCT_NOT_EXISTS = new ErrorCode(1_110_007_208,
            "产品不存在或已删除，无法登记 SN");

    ErrorCode SN_CODE_EMPTY = new ErrorCode(1_110_007_209,
            "SN 码不能为空，请检查是否有空行或多余的分隔符");

    /** 出库仓库与 SN 入库仓库不一致：不拦的话 A 仓的码会被记成 B 仓出库，账实立刻错位 */
    ErrorCode SN_WAREHOUSE_MISMATCH = new ErrorCode(1_110_007_210,
            "SN 码 {} 属于仓库 {}，与本次出库仓库 {} 不一致。请换货或选择正确仓库");

}
