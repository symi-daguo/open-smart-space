/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理后台 - 分享活动时间线 Response VO。
 *
 * <p>不返回来源 IP 与浏览器 UA：这两个字段只用于内部审计，管理端回看轨迹不需要它们。
 */
@Schema(description = "管理后台 - 分享活动时间线 Response VO")
@Data
public class PlanShareActivityRespVO {

    @Schema(description = "活动编号")
    private Long id;

    @Schema(description = "所属分享记录编号")
    private Long shareId;

    @Schema(description = "所属方案编号")
    private Long planId;

    @Schema(description = "活动类型：open / page / dwell / receipt / control")
    private String type;

    @Schema(description = "活动类型中文名：打开 / 翻页 / 停留 / 回执 / 设备操作")
    private String typeName;

    @Schema(description = "翻页页码")
    private Integer pageNo;

    @Schema(description = "停留时长毫秒")
    private Integer dwellMs;

    @Schema(description = "活动详情")
    private String detail;

    @Schema(description = "活动时间")
    private LocalDateTime createTime;
}
