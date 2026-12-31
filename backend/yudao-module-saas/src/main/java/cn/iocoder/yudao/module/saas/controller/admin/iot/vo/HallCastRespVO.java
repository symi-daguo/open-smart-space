/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 展厅投屏演示 Response VO")
@Data
public class HallCastRespVO {

    @Schema(description = "电视是否已切到演示页")
    private Boolean tvOk;

    @Schema(description = "电视打开的地址")
    private String tvUrl;

    @Schema(description = "电视这一步的说明（失败时是可直接照做的原因）")
    private String tvMessage;

    @Schema(description = "播报是否成功")
    private Boolean ttsOk;

    @Schema(description = "播报这一步的说明")
    private String ttsMessage;

    @Schema(description = "总耗时（毫秒）")
    private Long totalMs;
}
