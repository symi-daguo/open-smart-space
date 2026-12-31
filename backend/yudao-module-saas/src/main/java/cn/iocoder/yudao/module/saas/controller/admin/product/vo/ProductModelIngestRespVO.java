/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 产品 3D 模型入库 Response VO
 *
 * <p>只回显「入完库之后要拿到的几个数」：前端/Agent 拿 id 去关联，拿 fileUrl 去加载，
 * 拿 hash/size/triangles 做缓存与「值不值得加载精模」的判断。
 */
@Schema(description = "管理后台 - 产品 3D 模型入库 Response VO")
@Data
public class ProductModelIngestRespVO {

    @Schema(description = "模型记录编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long id;

    @Schema(description = "相对地址，由 nginx 按 /models/ 提供", example = "/models/1024/1024-L2-1a2b3c4d.glb")
    private String fileUrl;

    @Schema(description = "文件字节数", example = "48213")
    private Integer fileSize;

    @Schema(description = "sha256（64 位小写 hex）")
    private String fileHash;

    @Schema(description = "三角面数", example = "3860")
    private Long triangles;

    @Schema(description = "实测包围盒（米）：w=x、h=y、d=z")
    private Bbox bbox;

    @Schema(description = "LOD", example = "2")
    private Integer lod;

    @Schema(description = "包围盒，单位米")
    @Data
    public static class Bbox {

        @Schema(description = "宽（x 跨度，米）", example = "0.086")
        private Double w;

        @Schema(description = "高（y 跨度，米）", example = "0.086")
        private Double h;

        @Schema(description = "厚（z 跨度，米）", example = "0.0347")
        private Double d;
    }

}
