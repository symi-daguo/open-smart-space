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
 * 价格等级 DO（prd_price_level）
 *
 * 必须先有 DO 才建表：租户拦截器靠实体类判断要不要拼 tenant_id 条件，
 * 用原生 SQL 查一张没有 DO 的新表，会安静地跨租户读到别家的价格等级。
 *
 * 折扣率是「倍」不是「百分比」：0.8500 = 八五折。
 * 列类型 NUMERIC(5,4) 配 BigDecimal，不用 double —— 0.85 * 199 用 double 算出来是
 * 169.14999999999998，落到报价单上就是一分钱对不上账。
 */
@TableName("prd_price_level")
@Data
@EqualsAndHashCode(callSuper = true)
public class PriceLevelDO extends TenantBaseDO {

    /** 启用 */
    public static final int STATUS_ENABLED = 0;
    /** 停用 */
    public static final int STATUS_DISABLED = 1;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 等级名称，如 金牌代理 / 零售客户 */
    private String name;

    /** 等级编码，租户内唯一，统一大写去空格后落库 */
    private String code;

    /** 折扣率 0.01~1.00，乘最低零售价得到该等级的默认价 */
    private BigDecimal discountRate;

    /**
     * 是否默认等级
     *
     * 租户内最多一个（库里有部分唯一索引 uk_prd_price_level_default 兜底）。
     * 客户没挂等级时用它算价，所以这个开关直接决定「没配等级的客户看到什么价」。
     */
    private Boolean isDefault;

    /** 排序，越小越靠前 */
    private Integer sort;

    /** 0 启用 1 停用 */
    private Integer status;

    private String remark;

}
