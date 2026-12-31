/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 变更单客户确认 / 拒绝 Request VO
 *
 * 确认与拒绝是两个独立端点：结论一旦落库就是凭据，
 * 合并成一个「改状态」接口，备注留痕和确认时间很容易在后续改动里漏掉。
 */
@Schema(description = "管理后台 - 项目变更单确认/拒绝 Request VO")
@Data
public class ChangeOrderConfirmReqVO {

    @Schema(description = "变更单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "变更单编号不能为空")
    private Long id;

    @Schema(description = "确认意见 / 拒绝备注（可留空，最长 500 字）")
    private String confirmRemark;

}
