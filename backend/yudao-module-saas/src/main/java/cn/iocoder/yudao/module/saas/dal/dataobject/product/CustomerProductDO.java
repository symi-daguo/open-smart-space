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
 * 客户产品库 DO（prd_customer_product）
 *
 * 业务含义：业务员给某个客户单独维护的一份可用产品清单（可带专属价），
 * 客户在小程序里看到的就是这份清单。
 *
 * 一个客户 × 一个产品只有一条（库里有 uk_prd_customer_product 兜底，
 * 带 tenant_id —— 不带的话 A 租户的客户清单会挡住 B 租户同名 key 的插入）。
 */
@TableName("prd_customer_product")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerProductDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 客户编号 */
    private Long customerId;

    /** 产品编号 */
    private Long productId;

    /**
     * 客户专属价
     *
     * NULL = 没单独定价，取价时按「客户等级价 → 产品等级价 → 最低零售价」往下走。
     * 这里刻意允许 NULL：绝大多数产品按等级价走，只有少数需要单独谈价。
     */
    private BigDecimal price;

    /** 是否推荐给该客户（客户产品库里打「推荐」角标） */
    private Boolean recommended;

    /** 排序，越小越靠前 */
    private Integer sort;

    private String remark;

}
