/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 变更单创建 / 修改 Request VO
 *
 * 修改时仅草稿可改：单据一旦提交客户确认，内容冻结，避免事后改明细影响已确认结论。
 */
@Schema(description = "管理后台 - 项目变更单创建/修改 Request VO")
@Data
public class ChangeOrderSaveReqVO {

    @Schema(description = "变更单编号，修改时必填")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择项目")
    private Long projectId;

    @Schema(description = "变更标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "主卧增加智能窗帘")
    @NotBlank(message = "请填写变更标题")
    private String title;

    @Schema(description = "变更类型：add 增项 / reduce 减项 / brand 换品牌 / other 其他",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "add")
    @NotBlank(message = "请选择变更类型")
    private String changeType;

    @Schema(description = "变更金额（增项为正，减项可为负），不传按 0 处理")
    private BigDecimal amount;

    @Schema(description = "变更说明")
    private String description;

    @Schema(description = "变更明细数组")
    private List<ChangeOrderItemVO> items;

}
