/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 场景分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ScenePageReqVO extends PageParam {

    @Schema(description = "场景名称（模糊）", example = "回家")
    private String name;

    @Schema(description = "分类：回家 / 离家 / 观影 / 睡眠 / 会客 / 自定义", example = "回家")
    private String category;

    @Schema(description = "状态：0 草稿 1 已发布 2 已停用", example = "1")
    private Integer status;

}
