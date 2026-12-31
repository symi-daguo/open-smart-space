/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 设备修改 Request VO
 *
 * 这里**故意不提供** entityId / instanceId / state / attributes / available 字段：
 *   那几个是 HA 说了算的，本地改了下一轮同步就被刷回去，还会让人误以为能改。
 *   想改 HA 侧的实体名，应该去 HA 里改，或者用 friendlyName 覆盖显示名。
 *
 * 能改的只有「本地维护」的 5 个字段：关联产品、关联项目、房间、备注、显示名。
 */
@Schema(description = "管理后台 - 设备修改 Request VO")
@Data
public class DeviceUpdateReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "设备编号不能为空")
    private Long id;

    @Schema(description = "显示名", example = "客厅主灯")
    @Size(max = 128, message = "显示名不能超过 128 字")
    private String friendlyName;

    @Schema(description = "关联产品编号，传 null 表示取消关联")
    private Long productId;

    @Schema(description = "关联项目编号，传 null 表示取消关联")
    private Long projectId;

    @Schema(description = "方案里的房间名", example = "主卧")
    @Size(max = 64, message = "房间名不能超过 64 字")
    private String roomName;

    @Schema(description = "备注")
    @Size(max = 512, message = "备注不能超过 512 字")
    private String remark;
}
