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
 * 客户列表「搜索字段」配置 DO（表 crm_search_field）
 *
 * 管理员用它决定业务员在客户列表上能按什么条件筛。
 *
 * 继承 TenantBaseDO：tenant_id 由 TenantLineInnerInterceptor 自动拼，
 * 业务代码一行都不写 tenant_id（手写会变成 `tenant_id = 1 AND tenant_id = 1`）。
 * 也不写 deleted = 0：@TableLogic 对 Wrapper 查询自动追加，
 * 只有原生 @Select 才需要手写。
 *
 * 字段名故意叫 optionsJson 而不是 options：VO 里 options 是 List&lt;String&gt;，
 * 同名会让 BeanUtils 在 DO ↔ VO 拷贝时尝试「字符串转集合」，
 * 转换结果不可控（同 CustomerFieldDefDO / AftersaleDO.imagesJson 的踩坑记录）。
 * 编解码统一放在 Service 里做。
 */
@TableName(value = "crm_search_field", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerSearchFieldDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 筛选维度键，必须落在 CustomerSearchFieldServiceImpl.SUPPORTED_KEYS 里
     *
     * 不是自由文本：每个 key 都要能翻译成 crm_customer 上真实存在的列。
     * 数据库唯一索引 uk_crm_search_field_key 保证同租户同一维度只有一条。
     */
    private String fieldKey;

    /** 列表筛选区显示的名字，租户自己起（如「意向等级」） */
    private String fieldLabel;

    /** 字段类型：1 文本 2 下拉 3 日期 4 数值（见 FIELD_TYPE_* 常量） */
    private Integer fieldType;

    /**
     * 下拉候选，jsonb 存 JSON 数组字符串，如 ["A 级","B 级"]
     *
     * 非下拉类型统一落 "[]"（不用 NULL）：jsonb 列写 NULL 之后
     * 「没配选项」和「配了空」分不开，读取侧还要多判一次。
     */
    @TableField(value = "options", typeHandler = JsonbTypeHandler.class)
    private String optionsJson;

    /** 排序值，小的在前 */
    private Integer sort;

    /** 是否启用：1 启用 0 停用（列名就是 enabled，1=开，与 status=0 启用的口径相反） */
    private Integer enabled;
}
