/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 客户设置字典 新增 / 修改 Request VO
 */
@Schema(description = "管理后台 - 客户设置字典新增/修改 Request VO")
@Data
public class CustomerSettingDictSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    /**
     * 分组键
     *
     * 只有 6 个合法值（customer_level / customer_intent / customer_source /
     * follow_status / house_type / decoration_stage），由 Service 校验。
     * 这里不加 @Pattern：白名单在 Service 里维护，两边各写一份必然会漂。
     */
    @Schema(description = "分组键", requiredMode = Schema.RequiredMode.REQUIRED, example = "house_type")
    @NotBlank(message = "分组键不能为空")
    private String dictKey;

    @Schema(description = "选项名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "别墅")
    @NotBlank(message = "选项名称不能为空")
    @Size(max = 64, message = "选项名称不能超过 64 字")
    private String dictLabel;

    @Schema(description = "排序值，小的在前；新增不传时接到末尾", example = "3")
    private Integer sort;

    @Schema(description = "是否启用：1 启用 0 停用", example = "1")
    private Integer enabled;
}
