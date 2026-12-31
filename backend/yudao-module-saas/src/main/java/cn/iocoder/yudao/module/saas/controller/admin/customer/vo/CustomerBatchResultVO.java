/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户批量操作结果（捞取 / 退回公海）
 *
 * 批量操作不做「一条失败全批回滚」：勾了 10 条里有 3 条已经被别人捞走，
 * 剩下 7 条应该照样成功，否则业务员要一条条重试。
 * 失败的逐条放进 details，前端按行提示。
 */
@Schema(description = "管理后台 - 客户批量操作结果")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerBatchResultVO {

    @Schema(description = "成功条数", example = "3")
    private Integer success;

    @Schema(description = "失败条数", example = "1")
    private Integer failed;

    @Schema(description = "失败明细（逐条原因，成功时为空数组）", example = "[\"客户#12 不在公海\"]")
    private List<String> details;

    public static CustomerBatchResultVO of(int success, List<String> details) {
        return new CustomerBatchResultVO(success, details == null ? 0 : details.size(),
                details == null ? new ArrayList<>() : details);
    }
}
