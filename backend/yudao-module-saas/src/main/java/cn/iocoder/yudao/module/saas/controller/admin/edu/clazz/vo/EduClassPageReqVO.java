/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 班级 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class EduClassPageReqVO extends PageParam {

    @Schema(description = "班级名称（模糊）")
    private String name;

    @Schema(description = "课程编号")
    private Long courseId;

    @Schema(description = "讲师编号")
    private Long teacherId;

    @Schema(description = "状态：0 未开 1 招生中 2 已满 3 进行中 4 已结课")
    private Integer status;
}
