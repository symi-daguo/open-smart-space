/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 报名 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class EduEnrollmentPageReqVO extends PageParam {

    @Schema(description = "学员编号")
    private Long studentId;

    @Schema(description = "班级编号")
    private Long classId;

    @Schema(description = "报名状态：0 待审 1 通过 2 驳回 3 取消")
    private Integer status;

    @Schema(description = "缴费状态：0 未付 1 部分 2 已付 3 已退")
    private Integer payStatus;
}
