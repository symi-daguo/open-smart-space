/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - Agent API Key 分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AgentKeyPageReqVO extends PageParam {

    @Schema(description = "机器人账号编号", example = "1024")
    private Long robotUserId;

    @Schema(description = "状态：0 正常 1 停用", example = "0")
    private Integer status;

}
