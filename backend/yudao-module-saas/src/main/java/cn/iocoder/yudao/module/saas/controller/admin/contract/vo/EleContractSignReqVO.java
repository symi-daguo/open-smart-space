/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 签署 Request VO
 *
 * <h3>坐标口径：PDF 点，原点左下角</h3>
 * signX / signY / signW / signH 与模板字段的 absolute 模式<b>同一套坐标</b>，
 * 前端按 PDF 页面尺寸算好后提交（A4 纵向 595.28 × 841.89）。
 *
 * 为什么不收屏幕坐标：屏幕坐标要经过「渲染缩放比 → 页高 → 减框高」三步才能用，
 * 且这个换算依赖前端当时的缩放级别。签署是不可逆动作，把不确定的换算留在前端是隐患；
 * 前端本来就渲染着 PDF 画布，它知道页尺寸，一次算准比后端猜可靠。
 *
 * 若前端只有屏幕坐标，换算公式是：
 * {@code pdfY = pageHeight - screenY - height}
 */
@Schema(description = "管理后台 - 电子合同签署 Request VO")
@Data
public class EleContractSignReqVO {

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同编号不能为空")
    private Long id;

    @Schema(description = "印章编号，不传则用当前默认章")
    private Long sealId;

    @Schema(description = "盖章页码，从 1 开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择盖章页码")
    private Integer signPage;

    @Schema(description = "印章 X（PDF 点，左下原点）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择盖章位置")
    private Float signX;

    @Schema(description = "印章 Y（PDF 点，左下原点）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择盖章位置")
    private Float signY;

    @Schema(description = "印章宽（PDF 点）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择盖章区域")
    private Float signW;

    @Schema(description = "印章高（PDF 点）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择盖章区域")
    private Float signH;

    @Schema(description = "手写签名图片 URL（canvas 导出的 PNG，先走 /infra/file/upload）")
    private String signatureImageUrl;

}
