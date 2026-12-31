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
 * 产品 × 价格等级 覆盖价 DO（prd_price_level_price）
 *
 * 语义是「人手动改过的价」：**没有这一行** = 按「等级折扣率 × 最低零售价」自动算。
 *
 * 为什么不把算出来的价落库：
 *   折扣率一调（八折改七五折），落库的价全部过期，得批量刷一遍；
 *   漏刷一个产品，第二天就有一笔按旧价报出去的合同。
 *   现在只在读取时现算，改折扣立刻对全部未覆盖产品生效，覆盖过的保持原样。
 */
@TableName("prd_price_level_price")
@Data
@EqualsAndHashCode(callSuper = true)
public class PriceLevelPriceDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 价格等级编号 */
    private Long priceLevelId;

    /** 产品编号 */
    private Long productId;

    /** 该产品在该等级下的手工价，优先于「折扣率 × 最低零售价」 */
    private BigDecimal price;

}
