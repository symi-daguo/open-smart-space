/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 实例授权分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class GrantPageReqVO extends PageParam {

    @Schema(description = "HA 实例编号", example = "1")
    private Long instanceId;

    @Schema(description = "账号编号", example = "2")
    private Long userId;

    @Schema(description = "授权级别：1 查看 2 控制 3 管理", example = "1")
    private Integer grantLevel;

}
