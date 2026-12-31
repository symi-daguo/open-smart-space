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
 * 配单配置 DO（plan_config）—— 租户级单行
 *
 * 这张表**真的进算价**（PlanService.calculate 读它），不是存起来给页面看的：
 *   installFeeMode / debugFeeMode 决定附加费怎么算；discountEnabled=false 时折扣被忽略；
 *   minGrossRate 决定算价结果带不带 warn；showCostToSalesman 决定成本要不要对业务员隐藏。
 *
 * 费用模式：
 *   1 按产品数   value × 数量；value = 0 时沿用产品档案里的费用（默认值，保证不改历史金额）
 *   2 按金额比例 产品折后金额 × value / 100（整单一次）
 *   3 固定       整单固定 value 元（整单一次）
 */
@TableName("plan_config")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanConfigDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 1 按产品数 2 按金额比例 3 固定 */
    private Integer installFeeMode;
    private BigDecimal installFeeValue;

    /** 1 按产品数 2 按金额比例 3 固定 */
    private Integer debugFeeMode;
    private BigDecimal debugFeeValue;

    /** FALSE 时算价忽略折扣，一律按原价 */
    private Boolean discountEnabled;
    /** FALSE 时非超管在「方案成本」里看不到成本与毛利 */
    private Boolean showCostToSalesman;
    /** 最低毛利率（%），算价结果低于它时带 warn；NULL 表示不预警 */
    private BigDecimal minGrossRate;
}
