/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 课程 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class EduCoursePageReqVO extends PageParam {

    @Schema(description = "课程名称（模糊）", example = "方案设计")
    private String name;

    @Schema(description = "分类", example = "方案设计")
    private String category;

    @Schema(description = "难度：1 入门 2 进阶 3 高级", example = "2")
    private Integer level;

    @Schema(description = "状态：0 草稿 1 上架 2 下架", example = "1")
    private Integer status;
}
