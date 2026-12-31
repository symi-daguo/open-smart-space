/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 需求确认单生成方案草稿 Request VO")
@Data
public class RequirementPlanDraftReqVO {

    @Schema(description = "关联方案草稿已被删除时，是否强制重新生成并恢复关联；默认 false", example = "false")
    private Boolean force;

}