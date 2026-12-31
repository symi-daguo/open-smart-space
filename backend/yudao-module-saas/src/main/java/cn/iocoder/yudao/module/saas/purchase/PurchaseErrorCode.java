/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.purchase;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 采购管理错误码
 *
 * 号段 1_100_007_xxx 是采购板块独占的，与 enums/ErrorCodeConstants 里的
 * 客户(001)/产品(002)/方案(003)/品牌(004) 并列，互不覆盖。
 *
 * 为什么单独一个文件而不是塞进 ErrorCodeConstants：
 * ErrorCodeConstants 是多个板块共用的公共文件，并行开发时同时改它会互相覆盖，
 * 所以采购板块自带一份，只在本板块内 import。
 */
public interface PurchaseErrorCode {

    // ========== 供应商 1_100_007_0xx ==========
    ErrorCode SUPPLIER_NOT_EXISTS = new ErrorCode(1_100_007_000, "供应商不存在");
    ErrorCode SUPPLIER_NAME_DUPLICATE = new ErrorCode(1_100_007_001, "已存在同名供应商「{}」，请确认是否重复录入");
    ErrorCode SUPPLIER_DISABLED = new ErrorCode(1_100_007_002, "供应商「{}」已停用，不能用于新建采购单");
    ErrorCode SUPPLIER_IN_USE = new ErrorCode(1_100_007_003, "供应商「{}」已被采购单引用，请改为停用而不是删除");
    ErrorCode SUPPLIER_STATUS_INVALID = new ErrorCode(1_100_007_004, "供应商状态只能是 0 合作中 或 1 已停用");

    // ========== 采购单 1_100_007_1xx ==========
    ErrorCode ORDER_NOT_EXISTS = new ErrorCode(1_100_007_100, "采购单不存在");
    ErrorCode ORDER_ITEM_EMPTY = new ErrorCode(1_100_007_101, "采购单至少要有一行明细");
    ErrorCode ORDER_SUPPLIER_NOT_EXISTS = new ErrorCode(1_100_007_102, "采购单关联的供应商不存在");
    ErrorCode ORDER_PRODUCT_NOT_EXISTS = new ErrorCode(1_100_007_103, "采购明细里的产品不存在或已失效：{}");
    ErrorCode ORDER_QUANTITY_INVALID = new ErrorCode(1_100_007_104, "采购数量必须大于 0");
    ErrorCode ORDER_PRICE_INVALID = new ErrorCode(1_100_007_105, "采购单价不能为负数");
    ErrorCode ORDER_UPDATE_FORBIDDEN = new ErrorCode(1_100_007_106, "只有草稿或待审核的采购单可以修改，当前状态：{}");
    ErrorCode ORDER_DELETE_FORBIDDEN = new ErrorCode(1_100_007_107, "只有草稿或待审核的采购单可以删除，当前状态：{}");
    ErrorCode ORDER_SUBMIT_FORBIDDEN = new ErrorCode(1_100_007_108, "只有草稿的采购单可以提交审核，当前状态：{}");
    ErrorCode ORDER_APPROVE_FORBIDDEN = new ErrorCode(1_100_007_109, "只有待审核的采购单可以审核通过，当前状态：{}");
    ErrorCode ORDER_INSTOCK_FORBIDDEN = new ErrorCode(1_100_007_110, "只有已审核的采购单可以标记入库，当前状态：{}");
    ErrorCode ORDER_CANCEL_FORBIDDEN = new ErrorCode(1_100_007_111, "{}");
    ErrorCode ORDER_STATUS_INVALID = new ErrorCode(1_100_007_112, "采购单状态不能从「{}」直接变为「{}」");
    ErrorCode ORDER_WAREHOUSE_REQUIRED = new ErrorCode(1_100_007_113,
            "采购单没有指定入库仓库，且系统里没有默认仓库。请编辑采购单选择入库仓库，或先在库存管理里设置一个默认仓库");
    ErrorCode ORDER_STATUS_CHANGED = new ErrorCode(1_100_007_114,
            "采购单状态已被其他人变更（当前：{}），请刷新后重试");
    /** 取号撞唯一索引 uk_pur_order_no 或当日 4 位序号用尽：都不该生成 5 位编号 */
    ErrorCode ORDER_NO_CONFLICT = new ErrorCode(1_100_007_115,
            "采购单号生成冲突或当日号段已用尽（同时有人在建单），请稍后重试");
    /** 启用批次管理的产品，采购入库必须写批次，否则批次台账与库存永远对不上 */
    ErrorCode ORDER_BATCH_REQUIRED = new ErrorCode(1_100_007_116,
            "产品「{}」启用了批次管理，采购明细必须填写批次号");
    /** 详情/修改/删除/审核都要校验归属门店，避免跨门店改别人的采购单 */
    ErrorCode ORDER_NO_PERMISSION = new ErrorCode(1_100_007_117, "无权操作其他门店的采购单");
    /** 手工入库挂采购单回写时，单内没有该产品的待收明细 */
    ErrorCode ORDER_RECEIPT_PRODUCT_NOT_MATCH = new ErrorCode(1_100_007_118,
            "采购单「{}」中没有产品「{}」的待收明细，不能按此单入库");
    /** 本次入库数量超过该采购单对应产品的待收总量，防止超订/超收 */
    ErrorCode ORDER_RECEIPT_QTY_EXCEED = new ErrorCode(1_100_007_119,
            "入库数量超出采购单待收：产品「{}」待收 {}，本次入库 {}");
}
