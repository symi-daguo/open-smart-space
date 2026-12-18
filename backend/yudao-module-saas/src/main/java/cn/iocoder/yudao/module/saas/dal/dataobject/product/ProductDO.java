package cn.iocoder.yudao.module.saas.dal.dataobject.product;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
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
}
