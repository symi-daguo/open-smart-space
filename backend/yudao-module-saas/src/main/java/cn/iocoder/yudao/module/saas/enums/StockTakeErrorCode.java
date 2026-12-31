/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 库存盘点错误码（号段 1_110_003_0xx）
 *
 * 号段来源：1_110_001_xxx 已被「客户批量导入/导出」占用，
 * 1_110_002 / 1_110_003 在写入前 grep 过全仓库（java + sql + ts），均为空。
 * 盘点独占 0xx；与此同段位的出入库类型见 {@link StockInoutTypeErrorCode}（1xx），
 * 两者分开文件、分开子段，并行开发时不会互相改同一个文件。
 */
public interface StockTakeErrorCode {

    // ==================== 盘点单 1_110_003_0xx ====================
    ErrorCode STOCK_TAKE_NOT_EXISTS = new ErrorCode(1_110_003_000, "盘点单不存在");

    /**
     * 状态不允许：{}1 = 当前状态文案，{}2 = 想做的动作
     * 写成「当前状态 + 该做什么」而不是「禁止操作」，是因为盘点单在门店是多人接力：
     * 报「当前状态为已审核，不能修改实盘数」比「操作被拒绝」能直接告诉仓管员下一步。
     */
    ErrorCode STOCK_TAKE_STATUS_FORBIDDEN = new ErrorCode(1_110_003_001,
            "盘点单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode STOCK_TAKE_NO_CONFLICT = new ErrorCode(1_110_003_002,
            "盘点单号生成冲突（同时有人在建盘点单），请稍后重试");

    ErrorCode STOCK_TAKE_NOTHING_TO_COUNT = new ErrorCode(1_110_003_003,
            "该仓库当前没有账面库存，无法生成盘点明细。请确认仓库是否正确，或按产品范围指定要盘的产品");

    ErrorCode STOCK_TAKE_ITEM_NOT_EXISTS = new ErrorCode(1_110_003_004, "盘点明细不存在：{}");

    ErrorCode STOCK_TAKE_ITEM_NOT_IN_TAKE = new ErrorCode(1_110_003_005,
            "盘点明细 {} 不属于盘点单 {}，请刷新页面后重试");

    ErrorCode STOCK_TAKE_ACTUAL_QTY_INVALID = new ErrorCode(1_110_003_006, "实盘数量不能为负数");

    /** 提交审核前的完整性校验：漏录的行审核时会保持账面值，等于「没盘却算盘过了」 */
    ErrorCode STOCK_TAKE_ACTUAL_QTY_MISSING = new ErrorCode(1_110_003_007,
            "还有 {} 行未录入实盘数量，请录完再提交审核");

    ErrorCode STOCK_TAKE_APPROVED_IMMUTABLE = new ErrorCode(1_110_003_008,
            "盘点单已审核，不可修改、不可重新打开。如需调整请新建一张盘点单");

    /** v1.1.2：跨门店盘点单直读/直写拦截（锚点为仓库所属门店） */
    ErrorCode STOCK_TAKE_DEPT_NO_PERMISSION = new ErrorCode(1_110_003_010,
            "无权查看其他门店的盘点单");

    ErrorCode STOCK_TAKE_ADJUST_FAILED = new ErrorCode(1_110_003_009,
            "盘点差异落账失败：{}。整张单已回滚，库存未变动");

}
