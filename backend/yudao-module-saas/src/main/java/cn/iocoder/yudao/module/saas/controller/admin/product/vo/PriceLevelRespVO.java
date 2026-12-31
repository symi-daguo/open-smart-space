/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 价格等级 Response VO")
@Data
public class PriceLevelRespVO {

    private Long id;
    private String name;
    private String code;

    @Schema(description = "折扣率 0.01~1.00", example = "0.8500")
    private BigDecimal discountRate;

    @Schema(description = "是否默认等级")
    private Boolean isDefault;

    private Integer sort;
    private Integer status;
    private String remark;

    @Schema(description = "状态文案，便于前端直接展示", example = "启用")
    private String statusLabel;

    private LocalDateTime createTime;

}
