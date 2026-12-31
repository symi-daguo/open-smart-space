/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 3D 空间包响应 VO
 */
@Data
@Schema(description = "3D 空间包")
public class SpacePackageRespVO {

    @Schema(description = "包记录编号", example = "1024")
    private Long id;

    @Schema(description = "关联 HA 实例编号")
    private Long instanceId;

    @Schema(description = "关联项目编号")
    private Long projectId;

    @Schema(description = "包业务标识（manifest.package_id）", example = "ref-living-2026")
    private String packageKey;

    @Schema(description = "包版本", example = "1.0.0")
    private String version;

    @Schema(description = "manifest schema 版本")
    private String schemaVersion;

    @Schema(description = "包类型：reference / generated / custom")
    private String kind;

    @Schema(description = "包标题")
    private String title;

    @Schema(description = "单位：meter")
    private String units;

    @Schema(description = "坐标系：three.js-y-up")
    private String coordinateSystem;

    @Schema(description = "缩放模式：display / real")
    private String scaleMode;

    @Schema(description = "兼容的最低 HA 版本")
    private String minHaVersion;

    @Schema(description = "整包 SHA-256（导出时经 X-Bundle-Sha256 响应头回传）")
    private String bundleSha256;

    @Schema(description = "整包字节数")
    private Long bundleBytes;

    @Schema(description = "解压后文件条目数")
    private Integer fileCount;

    @Schema(description = "包统计 JSON（对象/房间/分区/场景/模型计数等）")
    private Map<String, Object> stats;

    @Schema(description = "1=正常 0=停用")
    private Integer status;

    @Schema(description = "乐观锁版本号")
    private Integer revision;

    @Schema(description = "导入时间")
    private LocalDateTime importedAt;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "manifest 原始 JSON（仅详情返回）")
    private Map<String, Object> manifest;

    @Schema(description = "对象清单（合并绑定 / 变换后的视图，仅详情返回）")
    private List<Map<String, Object>> objects;

    @Schema(description = "场景清单（合并绑定后的视图，仅详情返回）")
    private List<Map<String, Object>> scenes;

    @Schema(description = "墙体/户型壳层信息（来源：shell_glb / shell_walls / zone_bounds / none，仅详情返回）")
    private Map<String, Object> shell;

    @Schema(description = "Agent 接管摘要：绑定进度、场景动作映射与下一步建议（仅详情返回）")
    private Map<String, Object> handoff;
}
