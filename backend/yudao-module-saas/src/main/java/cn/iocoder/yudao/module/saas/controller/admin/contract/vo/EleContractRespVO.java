/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 电子合同 Response VO")
@Data
public class EleContractRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "合同编号")
    private String contractNo;

    @Schema(description = "模板编号")
    private Long templateId;
    @Schema(description = "模板名称")
    private String templateName;

    @Schema(description = "合同标题")
    private String title;

    @Schema(description = "客户编号")
    private Long customerId;
    @Schema(description = "客户姓名")
    private String customerName;

    @Schema(description = "项目编号")
    private Long projectId;
    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "方案编号")
    private Long planId;

    @Schema(description = "合同金额快照（建合同时取方案折后总额）")
    private BigDecimal contractAmount;

    @Schema(description = "1 草稿 2 待签署 3 已签署 4 已作废")
    private Integer status;
    @Schema(description = "状态文案，前端直接展示，不用再维护一份映射")
    private String statusLabel;

    @Schema(description = "字段值")
    private Map<String, Object> fieldValues;

    @Schema(description = "未签署版 PDF 地址")
    private String pdfUrl;
    @Schema(description = "签章版 PDF 地址（已签署才有）")
    private String signedPdfUrl;

    @Schema(description = "签署后 PDF 的 SHA-256")
    private String contentHash;
    @Schema(description = "上一版 PDF 的 SHA-256")
    private String prevHash;

    @Schema(description = "印章编号")
    private Long sealId;
    @Schema(description = "签署人编号")
    private Long signUserId;
    @Schema(description = "签署人姓名")
    private String signerName;
    @Schema(description = "签署时间")
    private LocalDateTime signTime;

    @Schema(description = "签署证据链（原始 JSON 数组）")
    private String signLog;

    @Schema(description = "归属部门")
    private Long deptId;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
