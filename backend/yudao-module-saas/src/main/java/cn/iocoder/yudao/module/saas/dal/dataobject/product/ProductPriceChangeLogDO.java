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
 * 产品批量改价审计 DO
 */
@TableName("prd_price_change_log")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductPriceChangeLogDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 同一批改价共用一个批次号 */
    private String batchId;

    private Long productId;

    private String productName;

    /** 改价字段：marketPrice / minRetailPrice / levelBasePrice / costPrice */
    private String priceField;

    private BigDecimal oldValue;

    private BigDecimal newValue;

    /** 调整方式：fixed / percent / delta */
    private String adjustMode;

    private BigDecimal adjustValue;

    private String operator;

    private String remark;
}