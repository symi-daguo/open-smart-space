/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 电子印章 Response VO")
@Data
public class EleSealRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "印章名称")
    private String name;

    @Schema(description = "印章类型：1 企业公章 2 合同章 3 个人签名章")
    private Integer type;

    @Schema(description = "印章图片 URL")
    private String imageUrl;

    @Schema(description = "图片原始像素宽")
    private Integer width;

    @Schema(description = "图片原始像素高")
    private Integer height;

    @Schema(description = "不透明度 10~100")
    private Integer opacity;

    @Schema(description = "是否默认章")
    private Boolean isDefault;

    @Schema(description = "1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
