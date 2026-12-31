/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 讲师 Response VO")
@Data
public class EduTeacherRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "姓名")
    private String name;
    @Schema(description = "头像 URL")
    private String avatar;
    @Schema(description = "联系电话")
    private String phone;
    @Schema(description = "职称 / 头衔")
    private String title;
    @Schema(description = "擅长领域")
    private String expertise;
    @Schema(description = "简介")
    private String intro;
    @Schema(description = "课时费")
    private BigDecimal hourlyRate;
    @Schema(description = "累计排课时数")
    private BigDecimal totalHours;
    @Schema(description = "状态：0 停用 1 启用")
    private Integer status;
    @Schema(description = "排序")
    private Integer sort;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
