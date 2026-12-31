/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 实例授权批量 Request VO
 *
 * 「按项目一次授完」和「勾几台实例授」走同一个接口：
 *   - instanceIds 非空 → 授这些实例；
 *   - projectId 非空   → 把该项目下所有实例展开后再授；
 *   - 两者都给 → 取并集（前端「项目 + 个别补几台」的场景）。
 */
@Schema(description = "管理后台 - 实例授权批量 Request VO")
@Data
public class GrantBatchReqVO {

    @Schema(description = "HA 实例编号集合，可为空", example = "[1,2]")
    private List<Long> instanceIds;

    @Schema(description = "项目编号，非空时展开成该项目下所有实例", example = "1")
    private Long projectId;

    /** 不带 @NotEmpty：没选人要报 GRANT_USER_REQUIRED，和其他接口的提示保持一致 */
    @Schema(description = "账号编号集合", requiredMode = Schema.RequiredMode.REQUIRED, example = "[2,3]")
    private List<Long> userIds;

    @Schema(description = "授权级别：1 查看 2 控制 3 管理", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer grantLevel;

    @Schema(description = "到期时间，为空表示长期有效")
    private LocalDateTime expireTime;

    @Schema(description = "备注")
    private String remark;

}
