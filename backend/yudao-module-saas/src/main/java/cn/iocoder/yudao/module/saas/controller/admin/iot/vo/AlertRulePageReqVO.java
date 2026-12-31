/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 告警规则分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AlertRulePageReqVO extends PageParam {

    @Schema(description = "规则名称（模糊）", example = "温度")
    private String name;

    @Schema(description = "类型：1 实例离线 2 设备离线 3 设备数值阈值", example = "3")
    private Integer type;

    @Schema(description = "是否启用", example = "true")
    private Boolean enabled;

    @Schema(description = "监控对象编号", example = "1")
    private Long targetId;

}
