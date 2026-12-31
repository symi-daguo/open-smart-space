/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

/**
 * 项目签约 Request VO
 *
 * 只有四样东西是必须的：签哪个项目、用哪个模板、合同叫什么、模板字段填什么。
 * 客户 / 方案 / 部门都不在这里传 —— 它们是项目的属性，Service 直接读项目行，
 * 让前端传等于允许「把 A 项目的合同挂到 B 客户名下」。
 */
@Schema(description = "管理后台 - 项目签约 Request VO")
@Data
public class ProjectSignReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "请选择要签约的项目")
    private Long projectId;

    @Schema(description = "合同模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择合同模板")
    private Long templateId;

    @Schema(description = "合同标题", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "大锅小区 3-1801 全屋智能施工合同")
    @NotBlank(message = "合同标题不能为空")
    @Size(max = 200, message = "合同标题不能超过 200 个字符")
    private String title;

    /**
     * 模板字段值，key 与模板 fields[].key 对应
     *
     * 用 Map 而不是 JSON 字符串：createContract 收的就是 Map，
     * 在这里转成字符串再让对方转回来，只会多一处转义出错的机会。
     */
    @Schema(description = "字段值 {\"partyA\":\"张三\"}")
    private Map<String, Object> fieldValues;

}
