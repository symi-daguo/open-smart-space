/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 另存为新方案（历史方案复用/改版）Request VO
 *
 * 复制源方案的房间名与产品清单生成一份新方案，按当前产品价重新算价；
 * 设计器坐标与户型图不继承（换客户或改版时户型可能已不同）。
 * 客户不传时沿用源方案客户；名称不传时为「源方案名 副本」。
 */
@Schema(description = "管理后台 - 方案另存为新方案 Request VO")
@Data
public class PlanCopyReqVO {

    @Schema(description = "源方案 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "源方案不能为空")
    private Long planId;

    @Schema(description = "新方案客户 id；不传时沿用源方案客户")
    private Long customerId;

    @Schema(description = "新方案名称；不传时为源方案名 + 副本")
    private String name;

    @Schema(description = "项目名称；不传时沿用源方案")
    private String projectName;

    @Schema(description = "方案说明；不传时沿用源方案")
    private String description;
}
