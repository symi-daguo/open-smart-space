/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.scoring.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 评分活动 Response VO")
@Data
public class ScoringEventRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "活动名称")
    private String name;
    @Schema(description = "活动说明")
    private String description;
    @Schema(description = "0 草稿 1 进行中 2 已结束 3 已结算")
    private Integer status;
    @Schema(description = "每场打分窗口秒数")
    private Integer scoreSeconds;
    @Schema(description = "全场基准 N")
    private Integer baseN;
    @Schema(description = "结算时间")
    private LocalDateTime settleTime;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "场次数")
    private Integer sessionCount;
    @Schema(description = "累计有效票数")
    private Integer voteCount;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
