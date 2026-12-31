/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * frp 端口池使用情况 Response VO
 *
 * usageRate 是百分比（0~100，保留两位），不是 0~1 的小数 ——
 * 前端 el-progress 的 :percentage 直接吃 0~100，省一层换算。
 */
@Schema(description = "管理后台 - frp 端口池使用情况 Response VO")
@Data
public class FrpPortUsageRespVO {

    @Schema(description = "服务端编号", example = "2048")
    private Long serverId;

    @Schema(description = "服务端名称", example = "示例 frps")
    private String serverName;

    @Schema(description = "端口池起始", example = "20000")
    private Integer portStart;

    @Schema(description = "端口池结束", example = "20999")
    private Integer portEnd;

    @Schema(description = "端口池总容量", example = "1000")
    private Integer totalCount;

    @Schema(description = "已占用端口数", example = "37")
    private Integer usedCount;

    @Schema(description = "剩余可用端口数", example = "963")
    private Integer availableCount;

    @Schema(description = "使用率（百分比，0~100）", example = "3.7")
    private Double usageRate;

    @Schema(description = "已占用的端口号列表（升序）")
    private List<Integer> usedPorts;

}
