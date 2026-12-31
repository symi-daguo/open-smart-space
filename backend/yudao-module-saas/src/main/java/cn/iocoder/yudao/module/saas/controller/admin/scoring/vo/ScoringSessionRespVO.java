/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.scoring.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 评分场次 Response VO")
@Data
public class ScoringSessionRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "活动编号")
    private Long eventId;
    @Schema(description = "排课课次编号")
    private Long scheduleId;
    @Schema(description = "讲师编号")
    private Long teacherId;
    @Schema(description = "讲师姓名")
    private String teacherName;
    @Schema(description = "第几场")
    private Integer sessionNo;
    @Schema(description = "0 未开始 1 打分中 2 已关闭 3 已抽奖 4 已结束")
    private Integer status;
    @Schema(description = "打分开始时间")
    private LocalDateTime scoreOpenTime;
    @Schema(description = "打分结束时间（含自动到时）")
    private LocalDateTime scoreCloseTime;
    @Schema(description = "剩余秒数；0 表示已关闭", example = "87")
    private Long remainSeconds;
    @Schema(description = "有效票数")
    private Integer voteCount;

    /** 当前 openid 是否已经打过本场：H5 进入时用它提前拦，避免填完 5 个维度才被后端拒 */
    private Boolean scored;
    @Schema(description = "备注")
    private String remark;
}
