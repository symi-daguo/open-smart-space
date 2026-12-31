/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 客户自定义字段错误码（号段 1_110_002_xxx）
 *
 * 为什么单独开一段：
 *   1_100_001_xxx 是客户 CRUD / 客户池（已用到 017），1_110_001_xxx 被客户导入导出占掉，
 *   1_100_002_xxx 是产品，1_100_003_xxx 是方案，1_100_004_xxx 是品牌配置。
 *   落笔前 grep 过全仓库（含前端与 SQL），1_110_002 没有任何引用。
 *
 * 字段值相关的错误码故意把「字段名」放进消息：租户配的字段名是他自己起的
 * （比如「房屋面积」「期望入住时间」），只说「值格式不对」用户根本不知道该改哪个框。
 */
public interface CustomerFieldErrorCode {

    // ==================== 字段定义 1_110_002_0xx ====================

    ErrorCode FIELD_NOT_EXISTS = new ErrorCode(1_110_002_000, "客户字段不存在或已被删除");
    ErrorCode FIELD_KEY_DUPLICATE = new ErrorCode(1_110_002_001, "字段编码【{}】已被占用，请换一个");
    ErrorCode FIELD_KEY_INVALID = new ErrorCode(1_110_002_002,
            "字段编码只能用小写字母开头、含小写字母/数字/下划线，长度 2-64，如 house_area");
    ErrorCode FIELD_TYPE_UNSUPPORTED = new ErrorCode(1_110_002_003,
            "不支持的字段类型【{}】，仅支持 text / number / date / select / multiselect");
    ErrorCode FIELD_OPTIONS_REQUIRED = new ErrorCode(1_110_002_004,
            "字段【{}】是单选/多选类型，至少要配置 2 个选项");
    ErrorCode FIELD_OPTIONS_DUPLICATE = new ErrorCode(1_110_002_005,
            "字段【{}】的选项有重复：{}");

    // ==================== 字段值 1_110_002_1xx ====================

    ErrorCode FIELD_VALUE_REQUIRED = new ErrorCode(1_110_002_100, "字段【{}】为必填项，不能为空");
    ErrorCode FIELD_VALUE_TOO_LONG = new ErrorCode(1_110_002_101,
            "字段【{}】内容不能超过 {} 字（当前 {} 字）");
    ErrorCode FIELD_VALUE_NOT_NUMBER = new ErrorCode(1_110_002_102, "字段【{}】必须是数字");
    ErrorCode FIELD_VALUE_NOT_DATE = new ErrorCode(1_110_002_103,
            "字段【{}】必须是日期，格式 yyyy-MM-dd");
    ErrorCode FIELD_VALUE_NOT_IN_OPTIONS = new ErrorCode(1_110_002_104,
            "字段【{}】的值【{}】不在可选项中，请从下拉里重新选择");
}
