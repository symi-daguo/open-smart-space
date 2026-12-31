/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.scoring.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 结算结果 Response VO")
@Data
public class ScoringResultRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "讲师编号")
    private Long teacherId;
    @Schema(description = "讲师姓名")
    private String teacherName;
    @Schema(description = "有效票数 K")
    private Integer validVotes;
    @Schema(description = "全场基准 N")
    private Integer baseN;
    @Schema(description = "被剔除的差额票数 K-N")
    private Integer droppedVotes;
    @Schema(description = "课程专业度总分（保留 N 张票求和，非平均）")
    private Integer d1Total;
    @Schema(description = "内容实用性总分")
    private Integer d2Total;
    @Schema(description = "现场表达力总分")
    private Integer d3Total;
    @Schema(description = "课件精致度总分")
    private Integer d4Total;
    @Schema(description = "价值启发性总分")
    private Integer d5Total;

    @Schema(description = "最终成绩（保留 N 张票的 5 维总分之和）")
    private Integer finalScore;
    @Schema(description = "名次")
    private Integer rankNo;
    @Schema(description = "结算时间")
    private LocalDateTime settleTime;
}
