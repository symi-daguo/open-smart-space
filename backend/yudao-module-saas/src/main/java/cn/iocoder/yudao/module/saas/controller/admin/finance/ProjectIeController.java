/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import jakarta.validation.Valid;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIePageRespVO;
import cn.iocoder.yudao.module.saas.service.finance.ProjectIeExportService;
import cn.iocoder.yudao.module.saas.service.finance.ProjectIeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 项目收支（项目维度汇总）
 *
 * 与 {@link VoucherController}（收支登记，一笔一行）是两回事：
 * 这一页回答的是「这个项目合同多少钱、已经收回多少、还差多少」。
 *
 * 权限点独立（saas:finance:project-ie:*）：能看「一笔一笔的钱」不等于能看
 * 「每个项目赚了多少」—— 后者是经营数据，通常只给店长及以上。
 */
@Tag(name = "管理后台 - 项目收支")
@RestController
@RequestMapping("/saas/finance/project-income-expense")
@Validated
public class ProjectIeController {

    @Resource
    private ProjectIeService projectIeService;
    @Resource
    private ProjectIeExportService projectIeExportService;

    @GetMapping("/page")
    @Operation(summary = "项目收支分页",
            description = "一行一个项目：合同总金额、业务回款、未回款、回款率。"
                    + "响应里同时带顶部汇总条，汇总与列表共用同一套筛选条件。"
                    + "deptId 会被服务端收束成当前登录人真正能看的范围")
    @PreAuthorize("@ss.hasPermission('saas:finance:project-ie:query')")
    public CommonResult<ProjectIePageRespVO> getProjectIePage(@Valid ProjectIePageReqVO reqVO) {
        return success(projectIeService.getProjectIePage(reqVO));
    }

    @GetMapping("/detail")
    @Operation(summary = "项目收支明细",
            description = "汇总头（合同额 / 已回款 / 未回款 / 回款率）+ 该项目全部收支流水（含支出）")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:project-ie:query')")
    public CommonResult<ProjectIeDetailRespVO> getProjectIeDetail(@RequestParam("projectId") Long projectId) {
        return success(projectIeService.getProjectIeDetail(projectId));
    }

    @GetMapping("/export")
    @Operation(summary = "导出项目收支",
            description = "CSV（UTF-8 带 BOM），列与列表页一致，按当前筛选条件导出；单次上限 5 万行")
    @PreAuthorize("@ss.hasPermission('saas:finance:project-ie:export')")
    public void export(ProjectIePageReqVO reqVO, HttpServletResponse response) throws IOException {
        // 不加 @Valid：导出要接受 pageSize 缺省，而 PageParam 上挂着 @NotNull/@Max(200)，
        // 校验失败会直接 400，用户点导出什么都没发生也看不到原因
        projectIeExportService.export(reqVO, response);
    }
}
