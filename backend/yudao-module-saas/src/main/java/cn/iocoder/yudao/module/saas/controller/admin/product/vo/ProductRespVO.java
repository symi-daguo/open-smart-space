package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 产品 Response VO")
@Data
public class ProductRespVO {

    private Long id;
    private String name;
    private String model;
    private String barcode;
    private Long categoryId;
    /** 类别名（联表填充，前端直接显示） */
    private String categoryName;
    private Long brandId;
    private String brandName;
    private String unit;

    private BigDecimal marketPrice;

    /**
     * 成本价（敏感）
     *
     * 只有拿到 saas:product:cost 权限的人才看得到。没有权限时 Controller 会把它置 null，
     * 靠 @JsonInclude(NON_NULL) 让它**整个字段不出现在 JSON 里** ——
     * 留着 null 等于告诉前端「这里有个成本价字段」，前端遮罩（****）只是障眼法，
     * 打开浏览器的 Network 面板照样能读到数。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal costPrice;

    private BigDecimal minRetailPrice;
    /** 等级基准价：定价体系的内部参数，同样是成本性质，无权限时不下发 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal levelBasePrice;

    private BigDecimal installFee;
    private BigDecimal debugFee;

    private Boolean enableSn;
    private Boolean enableBatch;
    private Boolean showOnMap;
    private Boolean allowDiscount;
    private Boolean countSurcharge;

    private String imageUrl;
    private String cadIcon;

    @Schema(description = "点位图标编号（prd_point_icon.id）", example = "1024")
    private Long pointIconId;

    @Schema(description = "点位图标标识，如 light-ceiling；设计器按它匹配图标", example = "light-ceiling")
    private String pointIconKey;

    @Schema(description = "点位图标预览地址（imageUrl 优先，没有则用 svg 源码由前端渲染）")
    private String pointIconUrl;

    @Schema(description = "点位图标类型：1 灯 2 开关 3 插座 4 传感器 5 窗帘 6 空调 7 面板 8 其他", example = "1")
    private Integer pointIconType;
    private String intro;
    private String baseParam;
    private String wiringPlan;

    private Integer status;
    private Boolean isCommon;
    private Boolean isPackage;
    private Boolean multiAttr;
    private LocalDateTime createTime;

    @Schema(description = "可见范围：1 私有 2 公开", example = "1")
    private Integer scope;

    @Schema(description = "可见范围名称，便于前端直接展示", example = "公开")
    private String scopeName;

    @Schema(description = "是否是别的租户的公开产品（前端据此禁用编辑/删除按钮）", example = "false")
    private Boolean readonly;
}
