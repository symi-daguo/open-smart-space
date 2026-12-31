/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 客户自定义字段定义 DO
 *
 * 表 crm_field_def 从建库起就存在，但一直没 DO —— 没有 DO 的表租户拦截器完全不生效
 * （TableInfoHelper.getTableInfo 返回 null 就直接跳过），原生 SQL 查出来是跨租户的。
 * 这个类存在的第一目的就是把这层保护挂上；继承 TenantBaseDO 后 tenant_id 由框架自动拼。
 *
 * options 是 jsonb（PG 强类型），必须 autoResultMap = true + JsonbTypeHandler，
 * 否则写入报 "column options is of type jsonb but expression is of type character varying"。
 * 字段名故意叫 optionsJson 而不是 options：VO 里 options 是 List&lt;String&gt;，
 * 同名会让 BeanUtils 在 DO ↔ VO 拷贝时尝试「字符串转集合」，转换结果不可控
 * （同 AftersaleDO.imagesJson 的踩坑记录）。编解码统一在 Service 里做。
 */
@TableName(value = "crm_field_def", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerFieldDefDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 字段编码：租户内唯一，也是 crm_customer_field_value.field_key 的关联键
     *
     * 用编码而不是 id 关联，是为了让字段值自带语义（导出 CSV、对接外部系统时
     * 一列叫 style_pref 比叫 1234567 有用）。代价是编码改名要连带迁移历史值，
     * 见 CustomerFieldServiceImpl.updateField。
     */
    private String fieldKey;

    /** 字段显示名，租户自己起，如「房屋面积」 */
    private String fieldName;

    /** 字段类型：text / number / date / select / multiselect（枚举见 CustomerFieldTypeEnum） */
    private String fieldType;

    /** 选项列表 JSON 数组，如 ["现代简约","新中式"]；仅 select / multiselect 有值 */
    @TableField(value = "options", typeHandler = JsonbTypeHandler.class)
    private String optionsJson;

    /** 是否必填（PG boolean 列，Java 侧必须是 Boolean，用 Integer 会报类型不匹配） */
    private Boolean required;

    /** PC 端是否显示 */
    private Boolean visibleWeb;

    /** 小程序端是否显示 */
    private Boolean visibleMp;

    /** 排序值，小的在前 */
    private Integer sort;

    /** 状态：0 启用 1 停用（对齐 CommonStatusEnum） */
    private Integer status;
}
