/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 项目变更单 Response VO")
@Data
public class ChangeOrderRespVO {

    @Schema(description = "变更单编号")
    private Long id;

    @Schema(description = "变更单号")
    private String changeNo;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "项目名称（后端按项目批量回填）")
    private String projectName;

    @Schema(description = "变更标题")
    private String title;

    @Schema(description = "变更类型：add / reduce / brand / other")
    private String changeType;

    @Schema(description = "变更类型文案，前端直接展示")
    private String changeTypeLabel;

    @Schema(description = "变更金额（增项为正，减项可为负）")
    private BigDecimal amount;

    @Schema(description = "变更说明")
    private String description;

    @Schema(description = "变更明细数组")
    private List<ChangeOrderItemVO> items;

    @Schema(description = "状态：1 草稿 2 待客户确认 3 已确认 4 已拒绝 5 已取消")
    private Integer status;

    @Schema(description = "状态文案，前端直接展示，不用再维护一份映射")
    private String statusLabel;

    @Schema(description = "客户确认备注")
    private String confirmRemark;

    @Schema(description = "客户确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
