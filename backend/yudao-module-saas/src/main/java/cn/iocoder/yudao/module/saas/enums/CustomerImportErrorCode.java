/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 客户批量导入 / 导出错误码（号段 1_110_001_xxx）
 *
 * 为什么单独一段：
 *   1_100_001_xxx 是客户 CRUD 的号段（CustomerServiceImpl 里 010-017 已经占掉一半），
 *   1_100_002_xxx 被产品导入 / 导出占掉（100 / 200 两个子段），
 *   1_100_01x_xxx 是 IoT 三件套共用段。敲定 1_110_001 之前 grep 过全仓库，
 *   没有第二条语句用过这个前缀（含 SQL 与前端）。
 *
 * 这里只放「整份文件级」的错误码 —— 行级问题（手机号重复、门店不存在）不抛异常，
 * 而是记到响应体的失败明细里带上行号，否则 500 行的文件第 1 行就抛，剩下 499 行看不见。
 */
public interface CustomerImportErrorCode {

    // ==================== 文件级 1_110_001_0xx ====================

    ErrorCode IMPORT_FILE_INVALID = new ErrorCode(1_110_001_000, "{}");
    ErrorCode IMPORT_TOO_MANY_ROWS = new ErrorCode(1_110_001_001,
            "单次最多导入 {} 行（本次 {} 行），请拆成 {} 份分批导入");
    ErrorCode IMPORT_HEADER_MISSING = new ErrorCode(1_110_001_002,
            "表头里没有「{}」列（可写成：{}），请先下载导入模板核对列名");
    /** 客户编号是 KH + yyyyMMdd + 4 位序号，一天最多 9999 个；导入量超过时只能拆日期或改编号规则 */
    ErrorCode IMPORT_CUSTOMER_NO_EXHAUSTED = new ErrorCode(1_110_001_003,
            "当天客户编号已用尽（超过 9999 个），今天无法再导入，请联系管理员或明天再导");

    // ==================== 导出 1_110_001_1xx ====================

    ErrorCode EXPORT_TOO_MANY_ROWS = new ErrorCode(1_110_001_100,
            "导出条数过多（当前 {} 条），请先筛选后再导出");
}
