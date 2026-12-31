/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 学员 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class EduStudentPageReqVO extends PageParam {

    @Schema(description = "姓名（模糊）", example = "张")
    private String name;

    @Schema(description = "手机号（模糊）", example = "138")
    private String phone;

    @Schema(description = "来源", example = "转介绍")
    private String source;

    @Schema(description = "状态：0 潜在 1 在读 2 结业 3 流失", example = "1")
    private Integer status;
}
