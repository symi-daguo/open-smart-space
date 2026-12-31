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

import java.math.BigDecimal;

/**
 * 套餐产品明细 DO
 */
@TableName("prd_product_bundle_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductBundleItemDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 套餐产品编号 */
    private Long packageProductId;

    /** 子产品编号 */
    private Long itemProductId;

    private BigDecimal quantity;

    /** 折扣率百分比（100 = 原价，0.01~100） */
    private BigDecimal discountRate;

    private Integer sort;
}