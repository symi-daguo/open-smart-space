/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 项目收支 - 分页响应（列表 + 总数 + 汇总）
 *
 * 为什么不用框架的 {@code PageResult}：这一页顶部要一条汇总（项目数 / 合同总额 /
 * 已回款 / 未回款 / 整体回款率），而 PageResult 只有 list + total。
 * 拆成两个接口的话，用户翻页时两次请求可能落在两个不同的筛选状态上，
 * 汇总条和表格就会互相矛盾。合成一个响应，一次查询一个口径，少一次往返。
 *
 * 字段名保持 list / total，与 PageResult 一致，前端分页组件不用改习惯。
 */
@Schema(description = "管理后台 - 项目收支分页 Response VO")
@Data
public class ProjectIePageRespVO {

    @Schema(description = "当前页数据")
    private List<ProjectIeRespVO> list;

    @Schema(description = "满足筛选条件的项目总数", example = "128")
    private Long total;

    @Schema(description = "汇总条（与筛选条件同口径）")
    private ProjectIeSummaryRespVO summary;
}
