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
 * 客户设置字典 DO（表 crm_setting_dict）
 *
 * 一个 dict_key 下挂多条 dict_label，用 dict_key 分组。
 * 分组键只有 6 个（见 CustomerSettingServiceImpl.DICT_GROUPS）：
 *   customer_level / customer_intent / customer_source /
 *   follow_status / house_type / decoration_stage
 *
 * 为什么不照抄原平台的 12 组：另外 6 组本项目没有任何字段引用，
 * 配了就是死数据，还会让设置页变成一张没人维护的空表。
 *
 * 继承 TenantBaseDO —— 租户条件、逻辑删除都由框架处理。
 */
@TableName("crm_setting_dict")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerSettingDictDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 分组键（6 个常量之一） */
    private String dictKey;

    /** 该组下的一个选项文案，同组内不允许重复 */
    private String dictLabel;

    /** 排序值，小的在前 */
    private Integer sort;

    /** 是否启用：1 启用 0 停用（停用后不出现在客户表单下拉里，历史值不动） */
    private Integer enabled;
}
