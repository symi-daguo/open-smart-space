/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 盘点单 Response VO
 *
 * 列表页不返回 items（一页 20 张单 × 上百行明细会撑爆响应），
 * 只有详情接口带 items。列表页展示的是 DO 上冗余的合计字段。
 */
@Schema(description = "管理后台 - 库存盘点 Response VO")
@Data
public class StockTakeRespVO {

    @Schema(description = "盘点单编号")
    private Long id;

    @Schema(description = "盘点单号")
    private String takeNo;

    @Schema(description = "仓库编号")
    private Long warehouseId;
    @Schema(description = "仓库名称")
    private String warehouseName;

    @Schema(description = "状态：1 草稿 2 盘点中 3 待审核 4 已审核 5 已作废")
    private Integer status;
    @Schema(description = "状态文案，前端直接展示，不用再维护一份映射")
    private String statusLabel;

    @Schema(description = "明细行数")
    private Integer itemCount;
    @Schema(description = "账面数量合计")
    private Integer bookQtyTotal;
    @Schema(description = "实盘数量合计")
    private Integer actualQtyTotal;
    @Schema(description = "盘盈数量合计")
    private Integer profitQtyTotal;
    @Schema(description = "盘亏数量合计")
    private Integer lossQtyTotal;
    @Schema(description = "盘盈金额合计")
    private BigDecimal profitAmount;
    @Schema(description = "盘亏金额合计")
    private BigDecimal lossAmount;

    @Schema(description = "经办人编号")
    private Long operatorId;
    @Schema(description = "经办人姓名")
    private String operatorName;

    @Schema(description = "提交审核时间")
    private LocalDateTime submitTime;

    @Schema(description = "审核人编号")
    private Long auditorId;
    @Schema(description = "审核人姓名")
    private String auditorName;
    @Schema(description = "审核时间")
    private LocalDateTime auditTime;
    @Schema(description = "审核意见")
    private String auditRemark;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "盘点明细，仅详情接口返回")
    private List<StockTakeItemRespVO> items;

}
