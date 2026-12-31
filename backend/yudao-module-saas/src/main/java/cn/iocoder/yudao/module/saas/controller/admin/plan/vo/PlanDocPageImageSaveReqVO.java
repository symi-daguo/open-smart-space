/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 保存页型配图 Request VO
 *
 * <p>只存 URL，不走 mediaAsset 间接层：我们的素材都是上传后直接拿地址，
 * 多一层 id 反而要处理「素材被删了配图怎么办」。
 */
@Schema(description = "管理后台 - 保存册子页型配图 Request VO")
@Data
public class PlanDocPageImageSaveReqVO {

    @Schema(description = "页型（小写）：overview / needs / spaces / scenes / devices / floorplan / quote / delivery",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "needs")
    @NotBlank(message = "页型不能为空")
    private String pageType;

    @Schema(description = "配图地址；传空串表示清除该页型的配图", example = "http://...")
    private String imageUrl;
}
