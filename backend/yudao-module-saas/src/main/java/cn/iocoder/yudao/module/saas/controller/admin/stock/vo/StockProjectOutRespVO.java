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

@Schema(description = "管理后台 - 项目出货单 Response VO")
@Data
public class StockProjectOutRespVO {

    @Schema(description = "出货单编号")
    private Long id;

    @Schema(description = "出货单号")
    private String outNo;

    @Schema(description = "项目编号")
    private Long projectId;
    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "仓库编号")
    private Long warehouseId;
    @Schema(description = "仓库名称")
    private String warehouseName;

    @Schema(description = "领用人姓名")
    private String receiverName;

    @Schema(description = "状态：1 草稿 2 待出货 3 已出货")
    private Integer status;
    @Schema(description = "状态文案")
    private String statusLabel;

    @Schema(description = "出货时间")
    private LocalDateTime outTime;

    @Schema(description = "明细行数")
    private Integer itemCount;
    @Schema(description = "数量合计")
    private Integer totalQty;
    @Schema(description = "成本合计")
    private BigDecimal totalCostAmount;

    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "明细，仅详情接口返回")
    private List<StockProjectOutItemRespVO> items;

    @Schema(description = "按施工阶段汇总的成本，仅详情接口返回")
    private List<StageCost> stageCosts;

    @Schema(description = "施工阶段成本汇总")
    @Data
    public static class StageCost {

        @Schema(description = "施工阶段名，空表示未填阶段")
        private String stageName;
        @Schema(description = "数量合计")
        private Integer quantity;
        @Schema(description = "成本合计")
        private BigDecimal amount;

    }

}
