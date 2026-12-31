/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 方案衍生单据错误码（一键下单 + 现场导出）
 *
 * 号段 1_100_050_xxx：写之前 grep 过全模块，1_100_001 ~ 1_100_017 与 020/030/040
 * 都已被占用（客户/产品/方案/品牌/项目/采购/库存/财务/售后/设备/IoT 看板），
 * 050 段是空的。子段划分：
 *   0xx 一键下单
 *   1xx 现场导出
 *
 * 为什么不塞进 ErrorCodeConstants：那个接口已经 200+ 行，
 * 且同一批需求由多个改动并行推进，往后追加会天天冲突。
 * 本模块已有 StockDocErrorCode / ProjectDocErrorCode 等按域拆文件的先例，照做即可。
 */
public interface PlanDocErrorCode {

    // ==================== 一键下单 1_100_050_0xx ====================

    /** {}1 = 当前状态文案，{@code 2} = 想做的动作 */
    ErrorCode PLAN_CONVERT_STATUS_FORBIDDEN = new ErrorCode(1_100_050_000,
            "方案当前状态为「{}」，不能{}. 只有草稿或待签单的方案可以下单");

    /**
     * 重复下单：必须把「已经生成过哪张单」说出来
     *
     * 只说「不能重复下单」的话，操作人第一反应是「我没下过啊」，
     * 然后开始连点、或者另建一个一模一样的方案 —— 两种处理都比告诉他单号更糟。
     *
     * 后半句刻意写「由管理员解除关联」而不是「点一下解除」：解绑入口（清空这几列）
     * 本次没有做，写成按钮会让人去找一个不存在的功能。
     */
    ErrorCode PLAN_CONVERT_ALREADY_DONE = new ErrorCode(1_100_050_001,
            "该方案已经生成过{} {}，不能重复下单。如确需重新下单，请先作废原单据，再由管理员解除方案上的单据关联");

    /** 并发抢占失败：说明另一个请求正在下同一张单 */
    ErrorCode PLAN_CONVERT_CONFLICT = new ErrorCode(1_100_050_002,
            "该方案正在被下单（可能是重复点击或他人同时操作），请刷新后确认单据列表");

    ErrorCode PLAN_CONVERT_ITEM_EMPTY = new ErrorCode(1_100_050_003,
            "没有可下单的点位，请至少勾选一行明细");

    /** {} = 数量 */
    ErrorCode PLAN_CONVERT_ITEM_NOT_IN_PLAN = new ErrorCode(1_100_050_004,
            "有 {} 个勾选的点位不属于该方案，请刷新页面后重试");

    ErrorCode PLAN_CONVERT_PROJECT_REQUIRED = new ErrorCode(1_100_050_005,
            "该方案还没有关联项目。项目出货单必须挂到具体项目上，请先选择或新建项目");

    ErrorCode PLAN_CONVERT_PROJECT_NOT_EXISTS = new ErrorCode(1_100_050_006,
            "选择的项目不存在、已作废或不属于你所在的门店");

    // ==================== 现场导出 1_100_050_1xx ====================

    ErrorCode PLAN_EXPORT_PLAN_NOT_EXISTS = new ErrorCode(1_100_050_100,
            "方案不存在或已被删除，无法导出");

    ErrorCode PLAN_EXPORT_EMPTY = new ErrorCode(1_100_050_101,
            "该方案还没有点位明细，没有可导出的内容");

    ErrorCode PLAN_EXPORT_FORMAT_INVALID = new ErrorCode(1_100_050_102,
            "导出格式只支持 csv 或 json");

    /** {} = 实际条数 */
    ErrorCode PLAN_EXPORT_TOO_MANY = new ErrorCode(1_100_050_103,
            "方案点位过多（{} 条），现场文档超过 2 万条基本不可用，请拆分成多个方案后再导出");

}
