/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 下发记录 Response VO")
@Data
public class DispatchRespVO {

    private Long id;
    private Long sceneId;
    private Long instanceId;
    private Long projectId;

    @Schema(description = "0 待下发 1 下发中 2 成功 3 部分失败 4 全部失败")
    private Integer status;

    private Integer totalActions;
    private Integer successActions;
    private Integer failedActions;

    private String errorMsg;
    /** 操作人 */
    private String operator;
    /** 备注，重试记录会写「重试自 #原id」 */
    private String remark;

    private LocalDateTime dispatchedAt;
    private LocalDateTime finishedAt;
    private LocalDateTime createTime;

    // ============ 仅详情返回 ============

    @Schema(description = "实际下发的动作 JSON（变量已替换），仅详情返回")
    private String payload;
    @Schema(description = "每条动作的执行结果 JSON，仅详情返回")
    private String result;

}
