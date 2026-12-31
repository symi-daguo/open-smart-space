/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 售后工单错误码（号段 1_100_030_xxx）
 *
 * 号段是售后板块独占的，与客户(001)/产品(002)/方案(003)/品牌(004)/采购(007) 并列。
 * 单独一个文件而不是塞进 ErrorCodeConstants：并行开发时同时改公共文件会互相覆盖。
 *
 * 状态机的错误信息要「说人话」：用户点错按钮时，看到「操作失败」只会来问客服；
 * 看到「待接收的工单不能直接完成，请先接单」才知道下一步该干什么。
 */
public interface AftersaleErrorCode {

    // ========== 工单主体 1_100_030_0xx ==========
    ErrorCode TICKET_NOT_EXISTS = new ErrorCode(1_100_030_000, "售后工单不存在");
    ErrorCode TICKET_NO_CONFLICT = new ErrorCode(1_100_030_001, "工单号生成冲突，请重试");
    ErrorCode TICKET_CUSTOMER_NOT_EXISTS = new ErrorCode(1_100_030_002, "工单关联的客户不存在");
    ErrorCode TICKET_TYPE_NOT_EXISTS = new ErrorCode(1_100_030_003, "售后类型不存在");
    ErrorCode TICKET_TYPE_DISABLED = new ErrorCode(1_100_030_004, "售后类型「{}」已停用，请换一个类型");
    ErrorCode TICKET_SOLUTION_NOT_EXISTS = new ErrorCode(1_100_030_005, "解决方式不存在");
    ErrorCode TICKET_UPDATE_FORBIDDEN = new ErrorCode(1_100_030_006, "只有待派单的工单可以修改，当前状态：{}");
    ErrorCode TICKET_STATUS_INVALID = new ErrorCode(1_100_030_007, "工单状态不合法：{}");
    ErrorCode TICKET_AMOUNT_INVALID = new ErrorCode(1_100_030_008, "成本与费用不能为负数");
    ErrorCode TICKET_URGENCY_INVALID = new ErrorCode(1_100_030_009, "紧急程度只能是 1 普通 或 2 紧急");

    // ========== 类型 / 解决方式 1_100_030_1xx ==========
    ErrorCode TYPE_NAME_DUPLICATE = new ErrorCode(1_100_030_100, "已存在同名售后类型「{}」");
    ErrorCode TYPE_IN_USE = new ErrorCode(1_100_030_101, "售后类型「{}」已被工单使用，请改为停用而不是删除");
    ErrorCode SOLUTION_NAME_DUPLICATE = new ErrorCode(1_100_030_102, "已存在同名解决方式「{}」");
    ErrorCode SOLUTION_IN_USE = new ErrorCode(1_100_030_103, "解决方式「{}」已被工单使用，请改为停用而不是删除");

    // ========== 状态流转 1_100_030_2xx ==========
    ErrorCode ASSIGN_FORBIDDEN = new ErrorCode(1_100_030_200, "只有待派单的工单可以派单，当前状态：{}");
    ErrorCode ASSIGN_USER_REQUIRED = new ErrorCode(1_100_030_201, "派单必须选择处理人");
    ErrorCode ACCEPT_FORBIDDEN = new ErrorCode(1_100_030_202, "只有待接收的工单可以接单，当前状态：{}");
    ErrorCode ACCEPT_NOT_ASSIGNEE = new ErrorCode(1_100_030_203, "只有被派单的人能接单");
    ErrorCode ARRIVE_FORBIDDEN = new ErrorCode(1_100_030_204, "只有服务中的工单可以登记到达，当前状态：{}");
    ErrorCode FINISH_FORBIDDEN = new ErrorCode(1_100_030_205,
            "当前工单是「{}」，不能直接完成，请先按「派单 → 接单 → 上门」的顺序操作");
    ErrorCode FINISH_SOLUTION_REQUIRED = new ErrorCode(1_100_030_206, "完成工单必须选择解决方式");
    ErrorCode CLOSE_FORBIDDEN = new ErrorCode(1_100_030_207, "只有已完成的工单可以关单，当前状态：{}");
    ErrorCode REJECT_FORBIDDEN = new ErrorCode(1_100_030_208, "只有待接收或服务中的工单可以退回，当前状态：{}");
    ErrorCode CANCEL_FORBIDDEN = new ErrorCode(1_100_030_209, "只有待派单或待接收的工单可以取消，当前状态：{}");
    ErrorCode AFTERSALE_NOT_ASSIGNEE = new ErrorCode(1_100_030_210,
            "只有这张工单的处理人本人可以操作（完工/关单/退回），请联系派单人或管理员");
    /** 已完成/已关单的工单已生成结算凭证，删除会让财务账实不符 */
    ErrorCode TICKET_DELETE_FORBIDDEN = new ErrorCode(1_100_030_211,
            "已完成或已关单的工单已生成财务结算凭证，不能删除；如录入有误请先处理财务凭证");

}
