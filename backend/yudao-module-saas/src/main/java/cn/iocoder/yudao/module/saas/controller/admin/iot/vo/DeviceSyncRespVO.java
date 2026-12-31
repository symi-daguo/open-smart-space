/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 设备同步结果 Response VO")
@Data
public class DeviceSyncRespVO {

    @Schema(description = "HA 返回的实体总数", example = "236")
    private Integer total;

    @Schema(description = "本次新增的设备数", example = "12")
    private Integer inserted;

    @Schema(description = "本次更新的设备数", example = "180")
    private Integer updated;

    @Schema(description = "跳过的非设备实体数（person / automation / sun 等）", example = "44")
    private Integer skipped;

    @Schema(description = "同步耗时（毫秒），前端用来提示「同步完成，用时 xx ms」", example = "860")
    private Long durationMs;
}
