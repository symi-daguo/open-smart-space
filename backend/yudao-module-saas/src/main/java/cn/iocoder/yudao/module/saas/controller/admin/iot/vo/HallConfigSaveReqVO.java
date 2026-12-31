/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 展厅投屏配置 保存 Request VO")
@Data
public class HallConfigSaveReqVO {

    @Schema(description = "编号（首次保存可空）")
    private Long id;

    @Schema(description = "HA 实例编号；留空取第一个可用实例")
    private Long instanceId;

    @Schema(description = "电视实体（HA androidtv 集成生成的 media_player.xxx）",
            example = "media_player.shou_ting_dian_shi")
    private String tvEntityId;

    @Schema(description = "播报设备实体：智能音箱或支持 TTS 的电视",
            example = "media_player.voice_assistant")
    private String ttsEntityId;

    @Schema(description = "TTS 服务域", example = "tts")
    private String ttsDomain;

    @Schema(description = "TTS 服务名", example = "speak")
    private String ttsService;

    @Schema(description = "文本参数名：智能音箱填 text，HA 通用 tts.speak 填 message", example = "text")
    private String ttsParam;

    @Schema(description = "演示页地址模板，{planId} 占位",
            example = "http://YOUR-HOST:18080/plan/viewer?id={planId}")
    private String castUrl;

    @Schema(description = "0 停用 1 启用", example = "1")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;
}
