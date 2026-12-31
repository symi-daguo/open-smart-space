/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.finance;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 财务管理错误码
 *
 * 号段：1_100_008_xxx（客户 001 / 产品 002 / 方案 003 / 品牌 004）</p>
 *
 * 单独放一个接口而不是塞进 ErrorCodeConstants，是为了让财务板块的错误码
 * 自成一体：并行开发时不用去改公共文件，也就不会和其他板块互相覆盖。
 */
public interface FinanceErrorCode {

    // ========== 凭证 1_100_008_00x ==========
    ErrorCode VOUCHER_NOT_EXISTS = new ErrorCode(1_100_008_000, "收支凭证不存在");
    ErrorCode VOUCHER_AMOUNT_INVALID = new ErrorCode(1_100_008_001, "金额必须大于 0");
    ErrorCode VOUCHER_AMOUNT_SCALE_INVALID = new ErrorCode(1_100_008_002, "金额最多保留两位小数");
    ErrorCode VOUCHER_BIZ_TYPE_INVALID = new ErrorCode(1_100_008_003, "收支类型只能是收入(1)或支出(2)");
    ErrorCode VOUCHER_INCOME_TYPE_REQUIRED = new ErrorCode(1_100_008_004, "收入凭证必须选择收入类别");
    ErrorCode VOUCHER_EXPENSE_TYPE_REQUIRED = new ErrorCode(1_100_008_005, "支出凭证必须选择支出类别");
    ErrorCode VOUCHER_DEPT_REQUIRED = new ErrorCode(1_100_008_006, "必须选择归属部门");
    /** 跨门店做账：非超管只能往「本部门 + 下级」记账，否则一把 key 能往任意门店记流水 */
    ErrorCode VOUCHER_DEPT_NO_PERMISSION = new ErrorCode(1_100_008_018,
            "无权往该门店记账：你只能给本部门（含下级）登记收支；跨门店做账请用超管账号");
    ErrorCode VOUCHER_PAY_TIME_REQUIRED = new ErrorCode(1_100_008_007, "收付款时间不能为空");
    ErrorCode VOUCHER_ALREADY_REVERSED = new ErrorCode(1_100_008_008, "凭证已冲正，不能重复冲正");
    ErrorCode VOUCHER_REVERSED_CANNOT_UPDATE = new ErrorCode(1_100_008_009, "已冲正的凭证不能修改，请新建一张凭证");
    ErrorCode VOUCHER_PERIOD_ARCHIVED = new ErrorCode(1_100_008_014,
            "账期 {} 已归档，不能补录/修改/删除凭证；如需调整请到「结存归档」页取消归档，处理完再重新归档");
    ErrorCode VOUCHER_NO_EXHAUSTED = new ErrorCode(1_100_008_017,
            "当日凭证号已用尽（同日同类型上限 9999 张），请联系管理员处理");

    // ========== 结存 1_100_008_01x ==========
    // 011 / 012 空号：归档现在允许覆盖（重新归档），「已归档不能重复归档 / 不能修改」的语义已取消
    ErrorCode BALANCE_PERIOD_INVALID = new ErrorCode(1_100_008_010, "账期格式必须为 YYYY-MM，例如 yyyy-MM");
    ErrorCode BALANCE_DEPT_REQUIRED = new ErrorCode(1_100_008_013, "归档必须指定部门");
    ErrorCode BALANCE_NOT_ARCHIVED = new ErrorCode(1_100_008_015, "该部门该账期还没有可重新归档的归档记录，请先归档");
    ErrorCode BALANCE_PERIOD_NOT_ENDED = new ErrorCode(1_100_008_016,
            "账期 {} 尚未结束，不能归档。归档是月结动作，请在下月 1 号之后再归档；只想看本月数字请用「对账」");
    ErrorCode BALANCE_DEPT_NO_PERMISSION = new ErrorCode(1_100_008_019,
            "无权查看或操作其他门店的结存数据：你只能处理本部门（含下级）的账期");

    // ========== 流水 1_100_008_02x ==========
    ErrorCode FLOW_NOT_EXISTS = new ErrorCode(1_100_008_020, "资金流水不存在");
    ErrorCode FLOW_CANNOT_DELETE = new ErrorCode(1_100_008_021, "资金流水是会计原始记录，只能冲正不能删除");
    ErrorCode FLOW_DEPT_NO_PERMISSION = new ErrorCode(1_100_008_022,
            "无权查看其他门店的资金流水：你只能查看本部门（含下级）的流水");

    // ========== 项目收支（项目维度汇总）1_100_008_03x ==========
    // 与「收支登记」是同一批数据的两个视角：那边一笔一行，这边一个项目一行，所以错误码也分开
    ErrorCode PROJECT_IE_PROJECT_NOT_EXISTS = new ErrorCode(1_100_008_030, "项目不存在或已被删除");
    ErrorCode PROJECT_IE_NO_PERMISSION = new ErrorCode(1_100_008_031,
            "无权查看其他门店的项目收支");
    ErrorCode PROJECT_IE_EXPORT_TOO_MANY_ROWS = new ErrorCode(1_100_008_032,
            "符合条件的项目有 {} 个，超过单次导出上限 {} 条，请先用筛选条件缩小范围");

    // ========== OCR 识别记录 1_100_008_04x ==========
    ErrorCode OCR_RECORD_NOT_EXISTS = new ErrorCode(1_100_008_040, "票据识别记录不存在");
    ErrorCode OCR_RECORD_DEPT_NO_PERMISSION = new ErrorCode(1_100_008_041,
            "无权查看其他门店的票据识别记录");
}
