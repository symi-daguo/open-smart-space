/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - frp 服务端分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class FrpServerPageReqVO extends PageParam {

    @Schema(description = "服务端名称，模糊匹配", example = "示例")
    private String name;

    @Schema(description = "状态：1 启用 0 停用", example = "1")
    private Integer status;

}
