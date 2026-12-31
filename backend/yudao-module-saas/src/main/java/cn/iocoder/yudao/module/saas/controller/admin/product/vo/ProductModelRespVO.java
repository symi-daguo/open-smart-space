/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import tools.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 产品 3D 模型列表 Response VO
 *
 * <p>含已停用的历史版本：模型换版是「新增行 + 旧行停用」，回滚时要能看到旧版还在。
 * status 必须下发给调用方，否则前端无法区分「当前生效的是哪一版」。
 */
@Schema(description = "管理后台 - 产品 3D 模型 Response VO")
@Data
public class ProductModelRespVO {

    @Schema(description = "模型记录编号", example = "2048")
    private Long id;

    @Schema(description = "产品编号", example = "1024")
    private Long productId;

    @Schema(description = "品类编号", example = "31")
    private Long categoryId;

    @Schema(description = "LOD：1=品类共享低模 2=单品精模", example = "2")
    private Integer lod;

    @Schema(description = "相对地址", example = "/models/1024/1024-L2-1a2b3c4d.glb")
    private String fileUrl;

    @Schema(description = "sha256")
    private String fileHash;

    @Schema(description = "文件字节数", example = "48213")
    private Integer fileSize;

    @Schema(description = "三角面数", example = "3860")
    private Integer triangles;

    @Schema(description = "包围盒（米）：w=x、h=y、d=z")
    private JsonNode bbox;

    @Schema(description = "材质风格", example = "default")
    private String materialStyle;

    @Schema(description = "状态：0=停用（被新版本顶掉） 1=启用", example = "1")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
