/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 丢单原因统计 Response VO
 */
@Schema(description = "管理后台 - 丢单原因统计 Response VO")
@Data
public class CustomerLostReasonStatVO {

    @Schema(description = "原因编码：price / competitor / budget / delay / no_need / other；空原因归为 other")
    private String reason;

    @Schema(description = "数量")
    private Long count;

    public CustomerLostReasonStatVO() {
    }

    public CustomerLostReasonStatVO(String reason, Long count) {
        this.reason = reason;
        this.count = count;
    }
}
