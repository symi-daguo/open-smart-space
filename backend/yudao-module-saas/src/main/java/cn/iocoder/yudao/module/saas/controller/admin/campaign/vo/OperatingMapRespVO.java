/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.campaign.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class OperatingMapRespVO {
    private Long deptId;
    private String deptName;
    private Long customerCount;
    private Long projectCount;
    private Long campaignCount;
    private Long campaignLeadCount;
}
