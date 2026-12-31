/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 售后类型/解决方式 Response VO")
@Data
public class AftersaleConfigRespVO {

    private Long id;
    private String name;
    private Integer sort;
    /** 0 启用 1 停用 */
    private Integer status;
    private LocalDateTime createTime;

}
