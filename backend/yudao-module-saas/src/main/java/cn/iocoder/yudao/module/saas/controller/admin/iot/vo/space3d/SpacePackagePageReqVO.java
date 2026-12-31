/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "3D 空间包分页请求 VO")
public class SpacePackagePageReqVO extends PageParam {

    @Schema(description = "关键字（标题 / 包标识）")
    private String keyword;

    @Schema(description = "关联项目编号")
    private Long projectId;
}
