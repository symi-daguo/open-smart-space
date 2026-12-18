package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 批量修改产品可见范围结果")
@Data
public class ProductScopeUpdateRespVO {

    @Schema(description = "实际改动的条数（本来就是目标范围的会跳过）", example = "8")
    private Integer updated;

    @Schema(description = "跳过（本来就是目标范围）的条数", example = "2")
    private Integer skipped;

}
