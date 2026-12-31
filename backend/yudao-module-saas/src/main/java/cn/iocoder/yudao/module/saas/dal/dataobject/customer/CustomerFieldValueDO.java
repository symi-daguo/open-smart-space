/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 客户自定义字段值 DO
 *
 * 一个客户 × 一个字段 = 一行，值统一存 TEXT，类型信息在 crm_field_def.field_type 上。
 * 为什么不按类型拆成 number_value / date_value 多列：字段是租户自己配的，
 * 类型随时可改，拆列等于把「改类型」变成一次数据迁移；TEXT 存、写入时按定义校验归一化
 * 已经能挡住脏数据（见 CustomerFieldServiceImpl.normalizeValue）。
 *
 * 注意：这张表建表时没有 creator / updater / create_time / update_time / deleted 五列，
 * BaseDO 会带这五个字段，必须先用 sql/crm-customer-field-index.sql 把列补齐，
 * 否则 MP 的 insert 会直接报「column "create_time" does not exist」。
 */
@TableName("crm_customer_field_value")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerFieldValueDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 客户编号 */
    private Long customerId;

    /** 字段编码，对应 crm_field_def.field_key */
    private String fieldKey;

    /**
     * 字段值（已归一化）
     *
     * text → 原样（首尾去空格）
     * number → BigDecimal.toPlainString()，避免 1E+3 这种科学计数法落库
     * date → yyyy-MM-dd
     * select → 选项字符串
     * multiselect → JSON 数组字符串，如 ["现代简约","新中式"]
     */
    private String fieldValue;
}
