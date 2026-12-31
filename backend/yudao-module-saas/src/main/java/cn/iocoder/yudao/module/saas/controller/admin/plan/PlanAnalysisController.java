/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanAnalysisReportReqVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanAnalysisPdfService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理后台 - 方案专业分析报告导出
 *
 * <p>权限复用既有的 {@code saas:plan:query}（只读报告），不新增菜单与权限点。
 * PDF 在内存里生成完再返回字节，失败可正常走 JSON 错误，不会下发半截残文件。
 */
@Tag(name = "管理后台 - 方案分析报告")
@RestController
@RequestMapping("/saas/plan/analysis")
@Validated
public class PlanAnalysisController {

    @Resource
    private PlanAnalysisPdfService planAnalysisPdfService;

    @PostMapping("/pdf")
    @Operation(summary = "导出方案专业分析报告 PDF",
            description = "携带当前层已运行的照度 / WiFi / 回路结果；未运行的小节在报告中写固定提示")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public ResponseEntity<byte[]> reportPdf(@RequestBody PlanAnalysisReportReqVO reqVO) {
        byte[] pdf = planAnalysisPdfService.generate(reqVO);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"plan-analysis-report.pdf\"");
        return new ResponseEntity<>(pdf, headers, HttpStatus.OK);
    }
}
