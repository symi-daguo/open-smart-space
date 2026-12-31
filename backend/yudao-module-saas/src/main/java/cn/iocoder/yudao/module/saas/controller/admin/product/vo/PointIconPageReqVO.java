/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 点位图图标分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PointIconPageReqVO extends PageParam {

    @Schema(description = "名称（模糊）", example = "吸顶灯")
    private String name;

    @Schema(description = "标识（模糊）", example = "light")
    private String iconKey;

    @Schema(description = "点位类型：1 灯 2 开关 3 插座 4 传感器 5 窗帘 6 空调 7 面板 8 其他", example = "1")
    private Integer pointType;

    @Schema(description = "是否启用；不传表示「启用 + 停用」都看", example = "true")
    private Boolean enabled;

}
