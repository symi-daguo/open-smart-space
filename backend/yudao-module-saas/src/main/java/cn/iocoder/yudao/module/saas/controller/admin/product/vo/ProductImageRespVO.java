/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 产品图片 Response VO")
@Data
public class ProductImageRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "产品编号")
    private Long productId;

    @Schema(description = "产品名称（分组页要显示是哪台设备的图，一次批量查产品名填充）")
    private String productName;

    @Schema(description = "图片地址")
    private String url;

    @Schema(description = "图片类型：1 主图 2 场景图 3 参数图 4 安装图 5 其他")
    private Integer imageType;

    @Schema(description = "图片类型中文名，前端直接显示，不用维护一份枚举")
    private String imageTypeName;

    @Schema(description = "图片分组编号")
    private Long groupId;

    @Schema(description = "排序")
    private Integer sort;

    @Schema(description = "是否主图（= imageType == 1），前端据此画左上角角标")
    private Boolean main;

    @Schema(description = "文件字节数")
    private Integer fileSize;

    private Integer width;
    private Integer height;

    private LocalDateTime createTime;
}
