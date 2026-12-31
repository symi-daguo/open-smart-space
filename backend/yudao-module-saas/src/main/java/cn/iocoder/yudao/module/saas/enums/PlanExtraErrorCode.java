/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 方案板块补缺：模板 / 配单配置 / 材料 错误码（号段 1_110_013_xxx）
 *
 * 号段确认：写入前 grep 过全仓库（java + sql + ts），
 * 1_110_001 ~ 1_110_012 已被占用（客户导入、盘点、采购增量、售后、合同等），
 * 1_110_013 全段为空。
 *
 * 子段划分（并行开发时各改各的段）：
 *   000-009 模板
 *   010-019 配单配置
 *   020-039 材料
 *
 * 命名冲突提醒：本文件刻意避开 ErrorCodeConstants 里已有的
 * PLAN_NOT_EXISTS / PLAN_NO_PERMISSION 等名字，需要时直接复用那边的常量
 * （方案不存在的语义在整个 plan 域只应该有一个说法）。
 */
public interface PlanExtraErrorCode {

    // ==================== 模板 1_110_013_0xx ====================

    ErrorCode TEMPLATE_NOT_EXISTS = new ErrorCode(1_110_013_000,
            "方案模板不存在或已被删除，请刷新列表后重试");

    ErrorCode TEMPLATE_SOURCE_NOT_EXISTS = new ErrorCode(1_110_013_001,
            "要转成模板的源方案不存在，请刷新列表后重试");

    /**
     * 空方案不能存成模板
     * 不拦的后果：模板库里一堆「0 个房间 0 个产品」的卡片，套用出来的是空方案，
     * 用户还得手工再配一遍，模板这个功能就等于没有。
     */
    ErrorCode TEMPLATE_SOURCE_EMPTY = new ErrorCode(1_110_013_002,
            "源方案没有任何产品明细，不能存为模板。请先在方案里配好产品");

    ErrorCode TEMPLATE_APPLY_EMPTY = new ErrorCode(1_110_013_003,
            "模板内容为空（没有房间或产品），无法套用。请重新选择一个模板");

    ErrorCode TEMPLATE_NAME_REQUIRED = new ErrorCode(1_110_013_004,
            "模板名称不能为空");

    // ==================== 配单配置 1_110_013_01x ====================

    ErrorCode CONFIG_FEE_MODE_INVALID = new ErrorCode(1_110_013_010,
            "{}的计算方式只能是 1 按产品数 / 2 按金额比例 / 3 固定，当前值：{}");

    ErrorCode CONFIG_FEE_VALUE_INVALID = new ErrorCode(1_110_013_011,
            "{}的数值不能为负数");

    /**
     * 比例模式必须给百分比
     * 不给就直接把 0.15 当成 15% 还是 0.15% 算，两种解释差 100 倍，
     * 必须在入口拦住而不是在上线后被财务发现。
     */
    ErrorCode CONFIG_FEE_RATIO_INVALID = new ErrorCode(1_110_013_012,
            "{}选「按金额比例」时，数值必须是 0 ~ 100 之间的百分数（例如 5 表示 5%）");

    ErrorCode CONFIG_MIN_GROSS_RATE_INVALID = new ErrorCode(1_110_013_013,
            "最低毛利率必须在 0 ~ 100 之间（不填表示不预警）");

    // ==================== 材料 1_110_013_02x ====================

    ErrorCode MATERIAL_NOT_EXISTS = new ErrorCode(1_110_013_020,
            "材料不存在或已被删除，请刷新材料库后重试");

    ErrorCode MATERIAL_NAME_REQUIRED = new ErrorCode(1_110_013_021,
            "材料名称不能为空");

    ErrorCode MATERIAL_QUANTITY_INVALID = new ErrorCode(1_110_013_022,
            "材料数量必须大于 0");

    ErrorCode MATERIAL_PRICE_INVALID = new ErrorCode(1_110_013_023,
            "材料单价不能为负数");

    ErrorCode MATERIAL_DISABLED = new ErrorCode(1_110_013_024,
            "材料「{}」已停用，不能再选进方案。请先在材料库里启用它");

    ErrorCode PLAN_MATERIAL_ITEM_EMPTY = new ErrorCode(1_110_013_025,
            "方案材料清单里有一行没有选材料，请补全或删除该行");

    ErrorCode PLAN_MATERIAL_NOT_EXISTS = new ErrorCode(1_110_013_026,
            "方案材料明细不存在，可能已被其他人删除，请刷新后重试");

    /**
     * 已被方案引用的材料不能删
     *
     * 不拦的后果：plan_material 里那几行还在，但联表查不到材料名，
     * 报价单上会出现一行「— 35.5 米 ¥0.00」，且再也修不回去（材料已经软删）。
     * 停用（status = 1）才是「不再对外提供但仍保留历史」的正确做法。
     */
    ErrorCode MATERIAL_IN_USE = new ErrorCode(1_110_013_027,
            "材料「{}」已经被 {} 个方案引用，不能删除。如果只是不想再选它，请把状态改成「停用」");

}
