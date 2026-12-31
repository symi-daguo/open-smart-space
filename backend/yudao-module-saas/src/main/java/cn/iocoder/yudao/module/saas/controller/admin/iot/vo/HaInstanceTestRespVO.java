/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 连接测试结果 VO
 *
 * 单个测试与批量健康检查共用一个结构：
 * 单实例时 id/name 也有值，前端不用区分两套解析逻辑。
 *
 * 注意 success=false 不是接口报错 —— 连不上是预期内的业务结果，
 * 后端照样返回 200，把原因放在 message 里，同时已经落库到 last_error。
 */
@Schema(description = "管理后台 - HA 实例连接测试结果 VO")
@Data
public class HaInstanceTestRespVO {

    @Schema(description = "实例编号", example = "1024")
    private Long id;

    @Schema(description = "实例名称", example = "总部 HA")
    private String name;

    @Schema(description = "是否连通", example = "true")
    private Boolean success;

    @Schema(description = "结果说明（失败时是原因）", example = "连接成功，HA 版本 2026.10.1")
    private String message;

    @Schema(description = "测试后的状态：0 未连接 1 在线 2 离线 3 异常", example = "1")
    private Integer status;

    @Schema(description = "HA 版本（成功时回填）", example = "2026.10.1")
    private String version;

    @Schema(description = "本次成功时间（失败时为空）")
    private LocalDateTime lastHeartbeat;

    @Schema(description = "耗时毫秒", example = "128")
    private Long costMillis;

}
