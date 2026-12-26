package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 产品规格行 Response VO")
@Data
public class ProductSpecRespVO {

    private Long id;
    private Long productId;
    private String specName;
    private String specValue;
    private String unit;
    private Integer sort;
}