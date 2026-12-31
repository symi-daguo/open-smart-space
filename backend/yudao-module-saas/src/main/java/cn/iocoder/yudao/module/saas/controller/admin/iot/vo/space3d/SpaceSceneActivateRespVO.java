/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 场景激活执行结果 VO（spec §5 /scene/activate）
 *
 * channel=native 表示直接调 HA 原生场景实体；derived 表示按 manifest 动作逐条下发。
 * unmapped 为未绑定设备、无法执行的对象；results 为逐条动作调用结果。
 */
@Data
@Schema(description = "场景激活执行结果")
public class SpaceSceneActivateRespVO {

    @Schema(description = "通道：native=原生场景实体；derived=派生动作逐条下发")
    private String channel;

    @Schema(description = "动作总数")
    private Integer totalActions;

    @Schema(description = "执行成功条数")
    private Integer successActions;

    @Schema(description = "执行失败条数")
    private Integer failedActions;

    @Schema(description = "未绑定设备 / 无法映射的对象标识列表")
    private List<String> unmapped = new ArrayList<>();

    @Schema(description = "逐条动作调用结果")
    private List<ActionResult> results = new ArrayList<>();

    /** 单条动作执行结果 */
    @Data
    @Schema(description = "单条动作执行结果")
    public static class ActionResult {

        @Schema(description = "包内对象标识")
        private String objectId;

        @Schema(description = "HA 实体 ID")
        private String entityId;

        @Schema(description = "设备域")
        private String domain;

        @Schema(description = "调用的 HA 服务")
        private String service;

        @Schema(description = "是否成功")
        private Boolean success;

        @Schema(description = "失败原因（成功时为空）")
        private String error;

        @Schema(description = "HTTP 状态码；0 表示连接未建立")
        private Integer httpStatus;
    }
}
