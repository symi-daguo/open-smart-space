/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 学员 Response VO")
@Data
public class EduStudentRespVO {

    @Schema(description = "编号")
    private Long id;
    @Schema(description = "学员编号")
    private String code;
    @Schema(description = "姓名")
    private String name;
    @Schema(description = "手机号")
    private String phone;
    @Schema(description = "性别：0 未知 1 男 2 女")
    private Integer gender;
    @Schema(description = "生日")
    private LocalDate birthday;
    @Schema(description = "头像 URL")
    private String avatar;
    @Schema(description = "来源")
    private String source;
    @Schema(description = "公司")
    private String company;
    @Schema(description = "职位")
    private String position;
    @Schema(description = "等级")
    private Integer level;
    @Schema(description = "累计购买课时")
    private BigDecimal totalHours;
    @Schema(description = "已消耗课时")
    private BigDecimal consumedHours;
    @Schema(description = "状态：0 潜在 1 在读 2 结业 3 流失")
    private Integer status;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
