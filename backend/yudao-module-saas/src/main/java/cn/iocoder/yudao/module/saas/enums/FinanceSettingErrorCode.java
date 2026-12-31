/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 财务基础配置错误码（号段 1_110_008_xxx）
 *
 * 号段是 grep 之后选的空段：1_110_001 ~ 1_110_007 已被客户、产品、库存/项目、售后、
 * 采购、IoT、Agent 占满，008 没人用。单独放一个接口而不是塞进 ErrorCodeConstants，
 * 是为了让「财务设置」这块自成一体：并行开发时不用改公共文件，也就不会互相覆盖。
 *
 * 分组：
 *   000-099 收支科目 fin_subject
 *   100-199 结算方式 fin_settlement_method
 */
public interface FinanceSettingErrorCode {

    // ==================== 一、收支科目 ====================

    ErrorCode FINANCE_SUBJECT_NOT_EXISTS = new ErrorCode(1_110_008_000, "收支科目不存在");

    ErrorCode FINANCE_SUBJECT_CODE_DUPLICATE = new ErrorCode(1_110_008_001,
            "科目编码「{}」在同方向下已存在，请换一个编码");

    ErrorCode FINANCE_SUBJECT_NAME_DUPLICATE = new ErrorCode(1_110_008_002,
            "科目名称「{}」在同方向下已存在，请换一个名称");

    /**
     * 内置项不许删：删掉之后历史凭证的 income_type / expense_type 就再也翻译不出中文名，
     * 收支列表会显示成一串英文编码。要「下线」请用停用。
     */
    ErrorCode FINANCE_SUBJECT_BUILT_IN_CANNOT_DELETE = new ErrorCode(1_110_008_003,
            "「{}」是系统内置科目，不能删除，只能停用");

    /** code 是写进 fin_voucher.income_type / expense_type 的值，改掉等于让已有凭证对不上号 */
    ErrorCode FINANCE_SUBJECT_CODE_IMMUTABLE = new ErrorCode(1_110_008_004,
            "系统内置科目的编码不允许修改（历史凭证按编码归类），只可改名称、排序和启用状态");

    /** 还有子科目：删父级会让子科目变成孤儿，凭证里记的科目再也归不了组 */
    ErrorCode FINANCE_SUBJECT_HAS_CHILDREN = new ErrorCode(1_110_008_005,
            "该科目下还有 {} 个子科目，请先处理子科目");

    /** 已被凭证引用：删掉后这些凭证的收支类别就成了无法翻译的孤儿值 */
    ErrorCode FINANCE_SUBJECT_IN_USE = new ErrorCode(1_110_008_006,
            "该科目已被 {} 张凭证使用，不能删除，只能停用");

    ErrorCode FINANCE_SUBJECT_DIRECTION_INVALID = new ErrorCode(1_110_008_007, "方向只能是 1（收入）或 2（支出）");

    ErrorCode FINANCE_SUBJECT_STATUS_INVALID = new ErrorCode(1_110_008_008, "状态只能是 0（启用）或 1（停用）");

    /** 只支持两级：父级必须自己也是无父级的一级科目 */
    ErrorCode FINANCE_SUBJECT_PARENT_NOT_LEVEL1 = new ErrorCode(1_110_008_009,
            "只支持两级科目，上级科目必须是一级科目");

    /** 收入科目不能挂在支出科目下：凭证的 income_type / expense_type 是两列，挂错了永远对不上账 */
    ErrorCode FINANCE_SUBJECT_PARENT_DIRECTION_MISMATCH = new ErrorCode(1_110_008_010,
            "上级科目的方向与当前科目不一致");

    ErrorCode FINANCE_SUBJECT_PARENT_IS_SELF = new ErrorCode(1_110_008_011, "上级科目不能是自己");

    /** 二级科目不能再挂子级：再挂就是三级，凭证下拉里会分不清该选哪一层 */
    ErrorCode FINANCE_SUBJECT_MAX_LEVEL = new ErrorCode(1_110_008_012,
            "「{}」已经是二级科目，不能再挂子科目");

    // ==================== 二、结算方式 ====================

    ErrorCode FINANCE_SETTLEMENT_NOT_EXISTS = new ErrorCode(1_110_008_100, "结算方式不存在");

    ErrorCode FINANCE_SETTLEMENT_CODE_DUPLICATE = new ErrorCode(1_110_008_101,
            "结算方式编码「{}」已存在，请换一个编码");

    ErrorCode FINANCE_SETTLEMENT_NAME_DUPLICATE = new ErrorCode(1_110_008_102,
            "结算方式名称「{}」已存在，请换一个名称");

    /**
     * 编码必须是数字：fin_voucher.pay_method 是 SMALLINT，编码就是写进这一列的值。
     * 允许 'CASH' 这种编码的前提是先改列类型，本次刻意不改（存量数据风险大于收益）。
     */
    ErrorCode FINANCE_SETTLEMENT_CODE_INVALID = new ErrorCode(1_110_008_103,
            "结算方式编码必须是 1 ~ 32767 之间的数字（凭证的收付方式列是数字类型）");

    /** 同一租户只能有一个默认结算方式 */
    ErrorCode FINANCE_SETTLEMENT_DEFAULT_CONFLICT = new ErrorCode(1_110_008_104,
            "「{}」已被设为默认结算方式，请先把它的默认取消");

    /** 默认结算方式不能停用/删除，否则新凭证的「收付方式」初始值会落空 */
    ErrorCode FINANCE_SETTLEMENT_DEFAULT_CANNOT_DISABLE = new ErrorCode(1_110_008_105,
            "默认结算方式不能停用或删除，请先把别的结算方式设为默认");

    /** 已被凭证引用：删掉后这些凭证的收付方式就成了无法翻译的数字 */
    ErrorCode FINANCE_SETTLEMENT_IN_USE = new ErrorCode(1_110_008_106,
            "该结算方式已被 {} 张凭证使用，不能删除，只能停用");

    ErrorCode FINANCE_SETTLEMENT_STATUS_INVALID = new ErrorCode(1_110_008_107, "状态只能是 0（启用）或 1（停用）");

}
