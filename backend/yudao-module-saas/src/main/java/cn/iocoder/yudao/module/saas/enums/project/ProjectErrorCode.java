/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums.project;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 项目施工模块错误码
 *
 * 号段：1_100_005_xxx（客户 1_100_001、产品 1_100_002、方案 1_100_003、品牌 1_100_004 已占用）
 *
 * 单独成接口而不是塞进 {@link cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants}：
 * 那个文件是别的模块在并行开发时也会改的公共文件，放进来必然冲突。
 */
public interface ProjectErrorCode {

    // ========== 项目 1_100_005_0xx ==========
    ErrorCode PROJECT_NOT_EXISTS = new ErrorCode(1_100_005_000, "项目不存在");
    ErrorCode PROJECT_DEPT_REQUIRED = new ErrorCode(1_100_005_001, "必须选择所属部门/门店");
    ErrorCode PROJECT_NAME_DUPLICATE = new ErrorCode(1_100_005_002, "同一部门下已存在同名项目，请确认是否重复创建");
    ErrorCode PROJECT_STATUS_INVALID = new ErrorCode(1_100_005_003, "项目状态不合法，只能是 1 待开工 / 2 施工中 / 3 已完成 / 4 已作废");
    /** 4 位当日序号用完：宁可报错，也不要生成 5 位编号破坏格式（与其它单据取号口径一致） */
    ErrorCode PROJECT_NO_CONFLICT = new ErrorCode(1_100_005_004, "项目编号生成失败：当日序号已用尽（超过 9999 个），请联系管理员");
    /** 删除前下游引用校验：有合同 / 收款凭证时禁止删项目 */
    ErrorCode PROJECT_HAS_DOWNSTREAM_REFERENCE = new ErrorCode(1_100_005_005,
            "项目「{}」还有 {} 份合同、{} 笔收款记录，不能删除。请先处理合同与收款");
    /** 新建 / 编辑项目时方案不存在或误选了模板 */
    ErrorCode PROJECT_PLAN_NOT_EXISTS = new ErrorCode(1_100_005_006,
            "关联方案不存在或已被删除，请重新选择");
    /** 项目客户与方案客户不一致 */
    ErrorCode PROJECT_PLAN_CUSTOMER_MISMATCH = new ErrorCode(1_100_005_007,
            "方案所属客户与项目客户不一致，请确认是否选错了方案");
    /** 非法状态流转（如待开工直接跳到已完成） */
    ErrorCode PROJECT_STATUS_TRANSITION_FORBIDDEN = new ErrorCode(1_100_005_008,
            "项目状态不能从「{}」直接变更为「{}」");

    // ========== 施工任务 1_100_005_01x ==========
    ErrorCode PROJECT_TASK_NOT_EXISTS = new ErrorCode(1_100_005_010, "施工任务不存在");
    ErrorCode PROJECT_TASK_STATUS_INVALID = new ErrorCode(1_100_005_011, "任务状态不合法，只能是 0 待开始 / 1 进行中 / 2 已完成 / 3 已验收 / 4 已归档");
    /** 跨门店 / 越权访问其他门店的项目或任务（同租户猜 id 直达读写一律拒绝） */
    ErrorCode PROJECT_DEPT_FORBIDDEN = new ErrorCode(1_100_005_012, "无权操作其他门店的项目或任务");

    // ========== 施工模板 1_100_005_02x ==========
    ErrorCode PROJECT_TEMPLATE_NOT_EXISTS = new ErrorCode(1_100_005_020, "施工模板不存在");
    ErrorCode PROJECT_TEMPLATE_STAGES_INVALID = new ErrorCode(1_100_005_021, "模板阶段配置必须是合法的 JSON 数组，如 [{\"name\":\"深化设计\"}]");
    ErrorCode PROJECT_TEMPLATE_STAGES_EMPTY = new ErrorCode(1_100_005_022, "模板至少要配置一个施工阶段");
    ErrorCode PROJECT_TEMPLATE_STATUS_INVALID = new ErrorCode(1_100_005_023, "模板状态只能是 0 启用 / 1 停用");

    // ========== 项目签约 1_100_005_03x ==========
    /**
     * 状态不允许签约
     *
     * 第一个 {} 填当前状态文案，第二个 {} 填原因（哪个状态卡住了）。
     * 只说「不可签约」用户会反复点按钮，必须告诉他到底是哪一步挡住的。
     */
    ErrorCode PROJECT_SIGN_STATUS_FORBIDDEN = new ErrorCode(1_100_005_030,
            "项目当前状态为「{}」，不可签约：{}");
    /** 已有关联合同：不允许再建第二份 */
    ErrorCode PROJECT_SIGN_ALREADY_SIGNED = new ErrorCode(1_100_005_031,
            "该项目已关联合同，不能重复签约；如需换合同请先取消签约");
    /** 占位失败：并发点两次，第二次落在这里 */
    ErrorCode PROJECT_SIGN_CONFLICT = new ErrorCode(1_100_005_032,
            "该项目正在被其他人签约，请刷新后重试");
    /** 不在「签约中」，confirm / cancel 只能作用于签约中的项目 */
    ErrorCode PROJECT_SIGN_NOT_SIGNING = new ErrorCode(1_100_005_033,
            "该项目不在签约中状态，无法执行此操作");
    /** 合同还没签完就来确认 */
    ErrorCode PROJECT_SIGN_CONTRACT_NOT_SIGNED = new ErrorCode(1_100_005_034,
            "合同当前状态为「{}」，尚未签署完成，不能确认签约");
    /** 跨门店操作 */
    ErrorCode PROJECT_SIGN_DEPT_FORBIDDEN = new ErrorCode(1_100_005_035,
            "无权操作其他门店的项目");
    /** 已签署的合同不能取消签约（要终止应另签解除协议，而不是把已签的解绑） */
    ErrorCode PROJECT_SIGN_CANCEL_FORBIDDEN = new ErrorCode(1_100_005_036,
            "合同已签署完成，不能取消签约");
}
