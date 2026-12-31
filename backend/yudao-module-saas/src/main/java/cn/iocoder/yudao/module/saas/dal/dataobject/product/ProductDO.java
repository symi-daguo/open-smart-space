/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.product;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 产品 DO
 *
 * 核心设计：四层价格 + 五个业务开关。
 * 四层价格是智能家居渠道分销的关键——同一个产品对不同等级代理商价格不同，
 * 且最低零售价是报价的硬下限（击穿会亏钱，所以在服务层强校验）。
 */
@TableName("prd_product")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private String model;
    private String barcode;
    /** 所属产品系列 prd_series.id */
    private Long seriesId;
    /** 名称全拼（小写、无空格），用于拼音检索 */
    private String pinyin;
    /** 名称拼音首字母（小写），用于首字母检索 */
    private String pinyinAbbr;
    private Long categoryId;
    private Long brandId;
    private String unit;

    /** 市场价（对客户标价） */
    private BigDecimal marketPrice;
    /** 成本价（进货价，只有管理员可见） */
    private BigDecimal costPrice;
    /** 最低零售价（报价不可低于此价） */
    private BigDecimal minRetailPrice;
    /** 等级基准价（按客户价格等级取价的基准） */
    private BigDecimal levelBasePrice;

    /** 安装费 */
    private BigDecimal installFee;
    /** 调试费 */
    private BigDecimal debugFee;

    /** 序列号管理 */
    private Boolean enableSn;
    /** 批次号管理 */
    private Boolean enableBatch;
    /** 点位图显示 */
    private Boolean showOnMap;
    /** 参与打折 */
    private Boolean allowDiscount;
    /** 统计附加费 */
    private Boolean countSurcharge;

    private String imageUrl;
    private String cadIcon;
    /**
     * 点位图标（prd_point_icon.id）
     *
     * cadIcon 是历史字段，存的是散落的图片地址。新逻辑统一改为「选图标库里的一个图标」：
     * 方案设计器按 icon_key 认图标，产品必须指向同一条主数据才对得上。
     * 为空表示没选，设计器按方案的 point_type 兜底。
     */
    private Long pointIconId;
    private String intro;
    private String baseParam;
    private String wiringPlan;

    /** 0 有效 1 失效 */
    private Integer status;
    private Boolean isCommon;
    private Boolean isPackage;
    private Boolean multiAttr;

    /**
     * 可见范围：1 本租户私有 / 2 公开（所有租户可见，仅平台可改）
     *
     * 查询时的条件必须是 (tenant_id = 当前租户 OR scope = 2)，
     * 光靠租户拦截器会把公开产品也过滤掉（它是别的租户的数据）。
     */
    private Integer scope;

    /** 乐观锁版本号（预留，供后续并发保存使用） */
    private Integer revision;

    // ==================== 照明默认参数（设计器照度模拟默认带入） ====================

    /** 光通量（流明 lm）；空表示未配置 */
    @TableField(value = "light_flux_lm", updateStrategy = FieldStrategy.ALWAYS)
    private Integer lightFluxLm;

    /** 额定功率（W，两位小数）；空表示未配置 */
    @TableField(value = "power_w", updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal powerW;

    /** 光束角（度），0-180；空表示未配置 */
    @TableField(value = "beam_angle_deg", updateStrategy = FieldStrategy.ALWAYS)
    private Integer beamAngleDeg;

    /** 色温（K）；空表示未配置 */
    @TableField(value = "color_temp_k", updateStrategy = FieldStrategy.ALWAYS)
    private Integer colorTempK;
}
