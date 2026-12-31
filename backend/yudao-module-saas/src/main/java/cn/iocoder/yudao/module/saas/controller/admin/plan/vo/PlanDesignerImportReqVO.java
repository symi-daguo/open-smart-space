/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 管理后台 - 导入外部户型设计器 JSON Request VO
 *
 * <p>入参是 house-plan-designer 导出的 v2 方案全集（一整段 JSON 字符串），
 * 不是结构化字段：外部设计器的 schema 会随版本演进，拆成 VO 字段的话
 * 对方加一个字段我们就得改一次，这里保持"原文透传 + 服务端解析"。
 */
@Schema(description = "管理后台 - 导入外部户型设计器 JSON Request VO")
@Data
public class PlanDesignerImportReqVO {

    @Schema(description = "方案编号（导入到哪个方案）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "户型图编号；为空则复用该方案第一张户型图，没有就新建一张")
    private Long floorplanId;

    @Schema(description = "设计器导出的原始 JSON 全文字符串", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请粘贴或上传设计器导出的 JSON")
    // 2 MB 上限：实测单方案约 12 KB（37 家具 / 8 房间），留 160 倍余量；
    // 不设上限时 nginx client_max_body_size 是 50m，等于允许把 50MB 塞进 TEXT 列。
    @Size(max = 2_000_000, message = "设计器 JSON 过大（超过 2MB），请检查是否选择了错误的文件")
    private String fileJson;

    @Schema(description = "比例尺：1 米等于多少像素；不传按 119 处理")
    private BigDecimal scaleRatio;

    @Schema(description = "楼层净高（米）；不传取 JSON 的 height/1000，再缺省 2.8")
    private BigDecimal ceilingHeight;
}
