/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * HA 实例 Save Request VO
 *
 * accessToken 只在「新增」时生效；修改时不读这个字段（服务层强制置空），
 * 改令牌必须走单独的 PUT /update-token 接口 —— 这样列表页误提交掩码值也冲不掉真令牌。
 */
@Schema(description = "管理后台 - HA 实例 Save Request VO")
@Data
public class HaInstanceSaveReqVO {

    @Schema(description = "编号，新增时为空", example = "1024")
    private Long id;

    @Schema(description = "实例名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "总部 HA")
    @NotEmpty(message = "实例名称不能为空")
    @Size(max = 64, message = "实例名称不能超过 64 字")
    private String name;

    @Schema(description = "HA 地址，含协议与端口", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "http://192.0.2.10:8123")
    @NotEmpty(message = "HA 地址不能为空")
    @Size(max = 256, message = "HA 地址不能超过 256 字")
    @Pattern(regexp = "^https?://.+$", message = "HA 地址需要以 http:// 或 https:// 开头")
    private String baseUrl;

    @Schema(description = "长期访问令牌，仅新增时生效；修改实例时该字段被忽略")
    @Size(max = 512, message = "令牌不能超过 512 字")
    private String accessToken;

    @Schema(description = "部署位置", example = "演示机房")
    @Size(max = 128, message = "部署位置不能超过 128 字")
    private String location;

    @Schema(description = "备注")
    @Size(max = 512, message = "备注不能超过 512 字")
    private String remark;

}
