/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 展厅投屏演示 Request VO")
@Data
public class HallCastReqVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "980001")
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "要播报的文本；留空则只投屏不播报",
            example = "现在为您演示回家模式，请注意客厅灯光与窗帘")
    private String ttsText;

    @Schema(description = "HA 实例编号；留空用展厅配置里的实例，再留空取第一个可用实例")
    private Long instanceId;
}
