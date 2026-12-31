/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 项目三单据错误码：验收单 / 派工单 / 巡检单（号段 1_110_004_xxx）
 *
 * 号段来源：1_110_001（客户批量导入导出）、1_110_002（客户字段）、
 * 1_110_003（库存盘点 + 出入库类型）已占用；1_110_004 写入前 grep 过全仓库
 * （java + sql + ts）为空。
 *
 * 子段划分（同一文件内分段，避免并行开发时互相改同一行）：
 *   0xx 验收单 / 1xx 派工单 / 2xx 巡检单与整改项
 *
 * 单独成接口而不是塞进 {@link ErrorCodeConstants}：那个文件是别的模块并行开发时
 * 也会改的公共文件，放进来必然冲突（与 {@link cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode}
 * 同一套理由）。
 */
public interface ProjectDocErrorCode {

    // ==================== 验收单 1_110_004_0xx ====================

    ErrorCode ACCEPTANCE_NOT_EXISTS = new ErrorCode(1_110_004_000, "验收单不存在");

    /**
     * 状态不允许：{}1 = 当前状态文案，{}2 = 想做的动作
     * 写成「当前状态 + 该做什么」而不是「禁止操作」：验收单是客户在场时签的，
     * 报「当前状态为已通过，不能修改」才能直接告诉现场人员下一步该找谁。
     */
    ErrorCode ACCEPTANCE_STATUS_FORBIDDEN = new ErrorCode(1_110_004_001,
            "验收单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode ACCEPTANCE_NO_CONFLICT = new ErrorCode(1_110_004_002,
            "验收单号生成冲突（同时有人在建验收单），请稍后重试");

    /** 唯一索引 uk_biz_acceptance_stage 的业务前置校验：草稿/待确认/已通过 视为「有效」 */
    ErrorCode ACCEPTANCE_STAGE_DUPLICATE = new ErrorCode(1_110_004_003,
            "该项目「{}」阶段已有一张有效验收单（草稿/待确认/已通过），不能重复创建。如需重新验收请先把原单作废");

    ErrorCode ACCEPTANCE_STAGE_REQUIRED = new ErrorCode(1_110_004_004,
            "请选择验收阶段。阶段取自项目的施工模板，未选阶段无法与施工进度对齐");

    ErrorCode ACCEPTANCE_REWORK_REMARK_REQUIRED = new ErrorCode(1_110_004_005,
            "结论为「需整改 / 不通过」时必须填写整改项，否则施工方不知道要改什么");

    ErrorCode ACCEPTANCE_PROJECT_CANCELLED = new ErrorCode(1_110_004_006,
            "项目已作废，不能创建验收单");

    // ==================== 派工单 1_110_004_1xx ====================

    ErrorCode DISPATCH_NOT_EXISTS = new ErrorCode(1_110_004_100, "派工单不存在");

    ErrorCode DISPATCH_STATUS_FORBIDDEN = new ErrorCode(1_110_004_101,
            "派工单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode DISPATCH_NO_CONFLICT = new ErrorCode(1_110_004_102,
            "派工单号生成冲突（同时有人在建派工单），请稍后重试");

    /** 同一项目同一阶段只能有一张未作废派工单（唯一索引 uk_biz_dispatch_slot） */
    ErrorCode DISPATCH_STAGE_OCCUPIED = new ErrorCode(1_110_004_103,
            "该项目「{}」阶段已有派工单（单号 {}）。同一阶段不能同时派给两个人，请先作废原单再重新派工");

    ErrorCode DISPATCH_WORKER_REQUIRED = new ErrorCode(1_110_004_104,
            "请指定派工对象：内部员工需选择具体人员，外部师傅需填写姓名与电话");

    ErrorCode DISPATCH_PLAN_DATE_INVALID = new ErrorCode(1_110_004_105,
            "计划完工日期不能早于计划开工日期");

    /** 已结算 = 这笔钱定了，改金额等于改已付款凭证 */
    ErrorCode DISPATCH_FEE_IMMUTABLE = new ErrorCode(1_110_004_106,
            "派工单已结算，工费金额不可修改。如需调整请作废后重新派工");

    ErrorCode DISPATCH_PROJECT_CANCELLED = new ErrorCode(1_110_004_107,
            "项目已作废，不能创建派工单");

    ErrorCode DISPATCH_FEE_INVALID = new ErrorCode(1_110_004_108, "工费金额不能为负数");

    ErrorCode DISPATCH_STAGE_REQUIRED = new ErrorCode(1_110_004_109,
            "请选择施工阶段。阶段取自项目的施工矩阵，未选阶段无法与施工进度对齐");

    // ==================== 巡检单 / 整改项 1_110_004_2xx ====================

    ErrorCode INSPECTION_NOT_EXISTS = new ErrorCode(1_110_004_200, "巡检单不存在");

    ErrorCode INSPECTION_STATUS_FORBIDDEN = new ErrorCode(1_110_004_201,
            "巡检单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode INSPECTION_NO_CONFLICT = new ErrorCode(1_110_004_202,
            "巡检单号生成冲突（同时有人在建巡检单），请稍后重试");

    ErrorCode INSPECTION_TYPE_INVALID = new ErrorCode(1_110_004_203,
            "巡检类型只能是 1 定期巡检 / 2 专项巡检 / 3 整改复检");

    ErrorCode INSPECTION_ITEMS_REQUIRED = new ErrorCode(1_110_004_204,
            "至少录入一个巡检项，空巡检单不能提交");

    ErrorCode INSPECTION_ITEM_INVALID = new ErrorCode(1_110_004_205,
            "第 {} 个巡检项缺少项名，或未标记是否合格");

    ErrorCode INSPECTION_ISSUE_NOT_EXISTS = new ErrorCode(1_110_004_206, "整改项不存在");

    ErrorCode INSPECTION_ISSUE_STATUS_INVALID = new ErrorCode(1_110_004_207,
            "整改项状态只能推进到 2 已整改 / 3 已复检");

    ErrorCode INSPECTION_REWORK_INCOMPLETE = new ErrorCode(1_110_004_208,
            "还有 {} 条整改项未处理完，不能提交为整改完成");

    ErrorCode INSPECTION_PROJECT_CANCELLED = new ErrorCode(1_110_004_209,
            "项目已作废，不能创建巡检单");

    // ==================== 项目变更单 1_110_004_3xx ====================

    ErrorCode CHANGE_ORDER_NOT_EXISTS = new ErrorCode(1_110_004_300, "变更单不存在");

    ErrorCode CHANGE_ORDER_STATUS_FORBIDDEN = new ErrorCode(1_110_004_301,
            "变更单当前状态为「{}」，不能{}。请刷新后确认单据状态");

    ErrorCode CHANGE_ORDER_NO_CONFLICT = new ErrorCode(1_110_004_302,
            "变更单号生成冲突（同时有人在建变更单），请稍后重试");

    ErrorCode CHANGE_ORDER_TITLE_REQUIRED = new ErrorCode(1_110_004_303, "请填写变更标题");

    ErrorCode CHANGE_ORDER_TYPE_INVALID = new ErrorCode(1_110_004_304,
            "变更类型只能是 add 增项 / reduce 减项 / brand 换品牌 / other 其他");

    ErrorCode CHANGE_ORDER_PROJECT_CANCELLED = new ErrorCode(1_110_004_305, "项目已作废，不能创建变更单");

}
