/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.stats;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 数据统计错误码
 *
 * 号段：1_100_009_xxx
 *   · 001-007 客户 / 产品 / 方案 / 品牌 / 项目 / 采购 / 库存 已被其他板块占用
 *   · 008 财务、010-020 设备与 Agent 也已占用，009 这一段留给统计
 *
 * 单独放一个接口而不是塞进 ErrorCodeConstants，是为了让统计板块自成一体：
 * 并行开发时不用去改公共文件，也就不会和其他板块互相覆盖。
 *
 * 统计是全读模块，理论上不会抛业务异常 —— 唯一的例外是日期区间非法
 * （前端拼错参数时必须明确报错，静默返回 0 会让老板以为这个月没做生意）。
 */
public interface StatsErrorCode {

    ErrorCode STATS_DATE_RANGE_INVALID = new ErrorCode(1_100_009_000, "开始日期不能晚于结束日期");

}
