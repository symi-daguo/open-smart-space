/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.delivery.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DeliveryCheckSaveReqVO {
    private Long id;
    private Long projectId;
    @Size(max = 128, message = "项目名称不能超过 128 字")
    private String projectName;
    private Integer phase;
    @NotBlank(message = "清单标题不能为空")
    @Size(max = 200, message = "清单标题不能超过 200 字")
    private String title;
    private String checklistJson;
    private Long ownerUserId;
    private LocalDateTime dueDate;
    @Size(max = 1000, message = "资料链接不能超过 1000 字")
    private String fileUrls;
    @Size(max = 500, message = "验收结论不能超过 500 字")
    private String result;
    private Long deptId;
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
