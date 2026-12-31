/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 接待登记分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ReceptionPageReqVO extends PageParam {
    private String keyword;
    private Integer status;
    private String source;
    private Long customerId;
    private Long projectId;
    private Long ownerUserId;
    private Long deptId;
}