/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.aftersale;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 售后类型 DO
 *
 * 类型是给「客户报修时说的第一句话」分类用的：不制冷 / 漏水 / 异响 / 不亮 / 无法联网 / 开关失灵 / 其他。
 * 不做成字典表（system_dict_data）的原因：门店要能自己加「地暖不热」这种本地化类型，
 * 而字典是平台级配置，门店改不了。
 */
@TableName("crm_aftersale_type")
@Data
@EqualsAndHashCode(callSuper = true)
public class AftersaleTypeDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private Integer sort;
    /** 0 启用 1 停用 */
    private Integer status;

}
