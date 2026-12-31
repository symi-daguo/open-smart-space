/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * SN 追溯 Response VO
 *
 * 一个 SN 的完整流转按时间正序返回（入库 → 出库 → 客户/项目），
 * 前端直接按顺序渲染时间轴，不用自己猜哪个字段代表哪一步。
 */
@Schema(description = "管理后台 - SN 追溯 Response VO")
@Data
public class StockSnTraceRespVO {

    @Schema(description = "SN 台账（产品/仓库/客户/项目名已补齐）")
    private StockSnRespVO sn;

    @Schema(description = "流转节点，按时间正序")
    private List<Node> nodes;

    @Schema(description = "SN 流转节点")
    @Data
    public static class Node {

        @Schema(description = "节点名称，如「入库」「销售出库」")
        private String title;

        @Schema(description = "发生时间")
        private String time;

        @Schema(description = "关联单据号")
        private String bizNo;

        @Schema(description = "补充说明：仓库 / 客户 / 项目")
        private String detail;

    }

}
