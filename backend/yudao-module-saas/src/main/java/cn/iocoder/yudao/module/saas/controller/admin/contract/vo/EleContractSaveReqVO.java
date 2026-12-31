/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 电子合同 新增/修改 Request VO")
@Data
public class EleContractSaveReqVO {

    @Schema(description = "编号，修改时必传")
    private Long id;

    @Schema(description = "模板编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择合同模板")
    private Long templateId;

    @Schema(description = "合同标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "大锅小区 3-1801 全屋智能施工合同")
    @NotBlank(message = "合同标题不能为空")
    @Size(max = 200, message = "合同标题不能超过 200 个字符")
    private String title;

    @Schema(description = "客户编号")
    private Long customerId;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "方案编号")
    private Long planId;

    /**
     * 字段值，key 与模板 fields[].key 对应
     *
     * 用 Map 而不是 JSON 字符串：jsonb 列的真身就是对象，让前端传 JSON 字符串
     * 会逼它在每个页面自己 JSON.stringify，转义一错就是「合同里出现 \" 和 \n」。
     */
    @Schema(description = "字段值 {\"partyA\":\"张三\"}")
    private Map<String, Object> fieldValues;

    @Schema(description = "归属部门，留空取当前登录人部门")
    private Long deptId;

}
