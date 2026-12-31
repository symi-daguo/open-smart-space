/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 项目变更单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ChangeOrderPageReqVO extends PageParam {

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "变更类型：add 增项 / reduce 减项 / brand 换品牌 / other 其他")
    private String changeType;

    @Schema(description = "状态：1 草稿 2 待客户确认 3 已确认 4 已拒绝 5 已取消")
    private Integer status;

    @Schema(description = "关键词（变更单号 / 标题模糊匹配）")
    private String keyword;

}
