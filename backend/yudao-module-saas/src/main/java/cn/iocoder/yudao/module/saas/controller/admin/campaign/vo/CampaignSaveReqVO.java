/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.campaign.vo;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class CampaignSaveReqVO {
    private Long id;
    private Long deptId;
    @NotBlank(message = "活动名称不能为空")
    private String name;
    private String channel;
    private Integer status;
    private BigDecimal budget;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer leadCount;
    private String remark;
}
