/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 项目收支 - 明细（汇总头 + 该项目的收支流水）
 *
 * 汇总头直接复用列表行的字段：用户在列表上看到「已回款 6.4 万、回款率 50%」，
 * 点开的抽屉必须给出完全一样的数，否则他会怀疑自己点错了行。
 */
@Schema(description = "管理后台 - 项目收支明细 Response VO")
@Data
public class ProjectIeDetailRespVO {

    @Schema(description = "汇总头（与列表行同口径）")
    private ProjectIeRespVO header;

    @Schema(description = "该项目的收支流水（按收付款时间倒序）")
    private List<ProjectIeFlowRespVO> flows;

    /**
     * 该项目的流水笔数合计
     *
     * 不是 flows.size() 的替代品 —— 抽屉里只取前 N 条时，这个数才代表真实笔数。
     */
    @Schema(description = "流水笔数", example = "12")
    private Long flowCount;
}
