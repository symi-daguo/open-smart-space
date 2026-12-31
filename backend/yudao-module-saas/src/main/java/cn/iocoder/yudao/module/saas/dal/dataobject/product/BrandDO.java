/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.product;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 品牌 DO
 *
 * 对应实测表单：品牌名称为唯一必填（限 20 字），
 * 属国 / 代理级别 / 行业排名都是自由文本（不是下拉），用于展示层面。
 */
@TableName("prd_brand")
@Data
@EqualsAndHashCode(callSuper = true)
public class BrandDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private String logoUrl;
    private String country;
    private String agentLevel;
    private String industryRank;
    private Integer sort;
    private Integer status;
}
