/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.finance;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 应收台账错误码
 *
 * 号段：1_100_008_05x（凭证 00x / 结存 01x / 流水 02x / 项目收支 03x / OCR 04x）
 * 单独一个接口而不是塞进 FinanceErrorCode，与财务板块其余错误码保持同一风格，
 * 并行开发时不改动公共文件。
 */
public interface ReceivableErrorCode {

    // ========== 应收台账 1_100_008_05x ==========
    ErrorCode RECEIVABLE_NOT_EXISTS = new ErrorCode(1_100_008_050, "应收节点不存在");
    ErrorCode RECEIVABLE_NAME_REQUIRED = new ErrorCode(1_100_008_051, "节点名称不能为空");
    ErrorCode RECEIVABLE_AMOUNT_INVALID = new ErrorCode(1_100_008_052, "应收金额必须大于 0");
    ErrorCode RECEIVABLE_AMOUNT_SCALE_INVALID = new ErrorCode(1_100_008_053, "金额最多保留两位小数");
    ErrorCode RECEIVABLE_STAGE_INVALID = new ErrorCode(1_100_008_054, "节点类型只能是定金/进度款/尾款/其他");
    ErrorCode RECEIVABLE_NOT_EDITABLE = new ErrorCode(1_100_008_055, "只有待收或部分收款的节点可以修改");
    ErrorCode RECEIVABLE_AMOUNT_LESS_THAN_RECEIVED = new ErrorCode(1_100_008_056, "修改后的应收金额不能小于已收金额");
    ErrorCode RECEIVE_AMOUNT_INVALID = new ErrorCode(1_100_008_057, "本次收款金额必须大于 0");
    ErrorCode RECEIVE_OVERFLOW = new ErrorCode(1_100_008_058, "本次收款加上已收金额不能超过应收金额");
    ErrorCode RECEIVE_NOT_ALLOWED = new ErrorCode(1_100_008_059, "已收清或已作废的节点不能再收款");
    ErrorCode RECEIVABLE_CANCEL_NOT_ALLOWED = new ErrorCode(1_100_008_060, "已收清或已有收款记录的节点不能作废");
    ErrorCode RECEIVABLE_DELETE_NOT_ALLOWED = new ErrorCode(1_100_008_061, "只有待收未收款或已作废的节点可以删除");
    ErrorCode RECEIVABLE_DEPT_NO_PERMISSION = new ErrorCode(1_100_008_062,
            "无权操作其他门店的应收节点：你只能处理本部门（含下级）的数据");
}
