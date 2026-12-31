/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 客户自定义字段类型
 *
 * 取值与建表注释 / 种子数据对齐：
 *   docs/design/数据库设计.md 写的是 text/number/select/date/file，
 *   business-schema.sql 的种子数据用了 number/date/select。
 *
 * 最终实现支持 5 种：text / number / date / select / multiselect。
 *   - file 没有实现：本项目没有客户附件上传通道（无文件表、无存储配置），
 *     写一个只有下拉选项、存不了文件的「附件」类型等于骗用户。
 *   - multiselect 在建表注释里没写，但单选/多选是智能空间平台原平台「自定义字段」表单里
 *     并列的两个控件，值统一存 JSON 数组字符串，加它不需要改表。
 *
 * 为什么用字符串码而不是数字码：field_type 是 VARCHAR(32)，历史种子数据已是 'number'，
 * 改成数字需要迁移；而且字符串码在库里自解释，直接查表就能看懂。
 */
@Getter
@AllArgsConstructor
public enum CustomerFieldTypeEnum {

    TEXT("text", "文本"),
    NUMBER("number", "数字"),
    DATE("date", "日期"),
    SELECT("select", "单选"),
    MULTI_SELECT("multiselect", "多选");

    /** 落库值，与 crm_field_def.field_type 一致 */
    private final String type;
    /** 中文名，拼错误提示用 */
    private final String name;

    /** 按落库值解析；不认识返回 null（由调用方抛业务异常，不要在这里抛） */
    public static CustomerFieldTypeEnum parse(String type) {
        if (type == null) {
            return null;
        }
        for (CustomerFieldTypeEnum value : values()) {
            if (value.type.equalsIgnoreCase(type)) {
                return value;
            }
        }
        return null;
    }

    /** 是否需要在 options 里配置可选项 */
    public boolean isOptionType() {
        return this == SELECT || this == MULTI_SELECT;
    }
}
