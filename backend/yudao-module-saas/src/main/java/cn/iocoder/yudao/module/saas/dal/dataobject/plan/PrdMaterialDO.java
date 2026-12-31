/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 材料库 DO（prd_material）—— 辅材：线缆 / 管材 / 支架等
 *
 * 为什么和 prd_product 分开：产品按点位安装、参与整单折扣、有最低零售价；
 * 材料按米/根消耗、不参与折扣、按数量 × 单价单算。混在一张表里
 * 会让算价、点位图、库存处处要加 if 分支。
 *
 * 金额一律 BigDecimal，且落库前 scale2（成本价/售价允许为 0，但不允许为负，Service 强校验）。
 */
@TableName("prd_material")
@Data
@EqualsAndHashCode(callSuper = true)
public class PrdMaterialDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private String model;
    /** 单位：米 / 卷 / 根 / 个 / 套 */
    private String unit;
    /** 分类：线缆 / 管材 / 支架 / 辅材 */
    private String category;
    private String spec;

    private BigDecimal costPrice;
    private BigDecimal salePrice;

    private Long supplierId;

    /** 0 有效 1 停用（与 prd_product.status 同口径） */
    private Integer status;
}
