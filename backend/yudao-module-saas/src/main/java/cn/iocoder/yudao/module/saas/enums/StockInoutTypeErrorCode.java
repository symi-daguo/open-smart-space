/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 出入库类型字典错误码（号段 1_110_003_1xx）
 *
 * 与 {@link StockTakeErrorCode}（1_110_003_0xx）同属一个 1_110_003 大段，但拆成两个文件：
 * 盘点与类型字典是两块独立的交付，分文件并行改不会冲突。
 */
public interface StockInoutTypeErrorCode {

    ErrorCode INOUT_TYPE_NOT_EXISTS = new ErrorCode(1_110_003_100, "出入库类型不存在");

    ErrorCode INOUT_TYPE_CODE_DUPLICATE = new ErrorCode(1_110_003_101,
            "类型编码「{}」已存在，请换一个编码");

    ErrorCode INOUT_TYPE_NAME_DUPLICATE = new ErrorCode(1_110_003_102,
            "类型名称「{}」已存在，请换一个名称");

    /**
     * 内置项不许删：删掉之后历史流水的 biz_type 就再也翻译不出中文名，
     * 流水列表里会显示成一串英文编码。要「下线」请用停用。
     */
    ErrorCode INOUT_TYPE_BUILT_IN_CANNOT_DELETE = new ErrorCode(1_110_003_103,
            "「{}」是系统内置类型，不能删除，只能停用");

    /** code 是写进 stock_flow.biz_type 的值，改掉等于让已有流水对不上号 */
    ErrorCode INOUT_TYPE_CODE_IMMUTABLE = new ErrorCode(1_110_003_104,
            "系统内置类型的编码不允许修改（历史流水按编码归类），只可改名称、排序和启用状态");

    /** 已被流水引用：删掉后这些流水就失去了类型归属 */
    ErrorCode INOUT_TYPE_IN_USE = new ErrorCode(1_110_003_105,
            "该类型已被 {} 条库存流水使用，不能删除，只能停用");

    ErrorCode INOUT_TYPE_DIRECTION_INVALID = new ErrorCode(1_110_003_106, "方向只能是 1（入）或 2（出）");

    ErrorCode INOUT_TYPE_STATUS_INVALID = new ErrorCode(1_110_003_107, "状态只能是 0（启用）或 1（停用）");

}
