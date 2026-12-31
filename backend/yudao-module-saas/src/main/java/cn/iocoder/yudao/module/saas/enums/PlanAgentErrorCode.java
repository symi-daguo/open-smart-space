/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 方案 Agent API 错误码（号段 1_110_017_xxx）
 *
 * <p>号段来源：写之前 grep 过全仓库（java + sql + ts + vue），1_110_017 为空。
 * 已占用：1_110_001 ~ 1_110_016（客户导入 / 客户增量 / 设计器 / 库存 / 采购 / 组织架构 …）。
 *
 * <p>为什么单独一个文件而不塞进 {@link ErrorCodeConstants}：那个类是并行开发时所有人都会动的
 * 公共文件，加行必然冲突；这套错误码只有 Agent 接口用得上。
 *
 * <p>方案不存在 / 无权限 这两个语义**复用** {@link ErrorCodeConstants} 的
 * PLAN_NOT_EXISTS / PLAN_NO_PERMISSION —— 同一个语义造两个码，前端按 code 分支时会漏。
 */
public interface PlanAgentErrorCode {

    /**
     * 文档校验未通过（validate 有 ERROR 时由 apply 抛出）
     *
     * <p>{}1 = 第一条 ERROR 的可读描述（含 path），让 Agent 不用二次调用就知道改哪。
     */
    ErrorCode PLAN_AGENT_DOC_INVALID = new ErrorCode(1_110_017_000, "设计文档校验未通过：{}");

    /** {}1 = 方案编号 */
    ErrorCode PLAN_AGENT_PLAN_NO_EXISTS = new ErrorCode(1_110_017_001,
            "方案编号「{}」已存在，请改用 mode=replace 或换一个编号");

    /** {}1 = 方案编号 */
    ErrorCode PLAN_AGENT_PLAN_NOT_EXISTS = new ErrorCode(1_110_017_002,
            "方案编号「{}」对应的方案不存在，请改用 mode=create");

    ErrorCode PLAN_AGENT_PLAN_NO_REQUIRED = new ErrorCode(1_110_017_003,
            "mode=replace / merge 必须提供 plan.planNo：它是定位现有方案的唯一锚点");

    /** {}1 = 超出项说明（房间 / 墙 / 点位 + 上限） */
    ErrorCode PLAN_AGENT_LIMIT_EXCEEDED = new ErrorCode(1_110_017_004,
            "设计文档超出单次上限：{}");

    ErrorCode PLAN_AGENT_MODE_INVALID = new ErrorCode(1_110_017_005,
            "mode 只能是 create / replace / merge，收到：{}");

}
