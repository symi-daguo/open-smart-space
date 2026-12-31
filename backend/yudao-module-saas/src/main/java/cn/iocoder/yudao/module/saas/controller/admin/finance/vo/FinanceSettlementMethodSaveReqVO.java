/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 结算方式 新增/修改 Request VO
 *
 * code 是数字字符串（'1' / '2' / …）：它会被原样写进 fin_voucher.pay_method（SMALLINT）。
 * 用字符串承接是为了让前端下拉统一按 code 传值，不用担心 JSON 里数字/字符串混用；
 * 「必须是数字」这条规则在 Service 里校验（注解表达不了「可转 int 且 &gt; 0」）。
 */
@Schema(description = "管理后台 - 结算方式 新增/修改 Request VO")
@Data
public class FinanceSettlementMethodSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "编码（数字字符串），即写进凭证收付方式的值", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1")
    @NotBlank(message = "结算方式编码不能为空")
    @Size(max = 32, message = "结算方式编码不能超过 32 个字符")
    private String code;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "现金")
    @NotBlank(message = "结算方式名称不能为空")
    @Size(max = 32, message = "结算方式名称不能超过 32 个字符")
    private String name;

    @Schema(description = "是否默认：新凭证的收付方式初始值取它", example = "true")
    private Boolean isDefault;

    @Schema(description = "排序，越小越靠前", example = "10")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    @Min(value = 0, message = "状态只能是 0（启用）或 1（停用）")
    @Max(value = 1, message = "状态只能是 0（启用）或 1（停用）")
    private Integer status;

}
