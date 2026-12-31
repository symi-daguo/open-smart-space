/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 验收结论确认 Request VO
 *
 * 结论用整数而不是直接传状态：前端只需要表达「客户签了通过 / 要求整改 / 不通过」，
 * 由服务端翻译成状态（3/4/5），避免前端传一个 status=1 把已确认的单据打回草稿。
 */
@Schema(description = "管理后台 - 项目验收结论确认 Request VO")
@Data
public class ProjectAcceptanceConfirmReqVO {

    @Schema(description = "验收单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "验收单编号不能为空")
    private Long id;

    @Schema(description = "验收结论：1 通过 2 整改 3 不通过", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择验收结论")
    @Min(value = 1, message = "验收结论只能是 1 通过 / 2 整改 / 3 不通过")
    @Max(value = 3, message = "验收结论只能是 1 通过 / 2 整改 / 3 不通过")
    private Integer conclusion;

    @Schema(description = "整改项（结论为整改/不通过时必填；也接受在单据上已填的整改备注）")
    private String reworkRemark;

    @Schema(description = "确认意见")
    private String confirmRemark;

}
