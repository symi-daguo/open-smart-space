/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanExportSummaryRespVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanExportFile;
import cn.iocoder.yudao.module.saas.service.plan.PlanExportService;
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
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 方案现场文件下发（导出中心）
 *
 * <h3>中文文件名的正确写法</h3>
 * <pre>
 * Content-Disposition: attachment; filename="FA..._设备点位表.csv"; filename*=UTF-8''%E8%AE%BE%E5%A4%87...
 * </pre>
 * 只写 {@code filename=设备点位表.csv} 时，HTTP 头按 ISO-8859-1 传输，
 * 浏览器收到的是乱码（这是本项目产品导出踩过的同一个坑）。
 * 所以两个都给：filename 走 ASCII 兜底（老浏览器），filename* 走 RFC 5987 的 UTF-8。
 *
 * <h3>为什么内容全在内存里生成完再写</h3>
 * 一旦 response 开始写字节，后面抛业务异常就只能给用户一个下载到一半的残文件；
 * 先拿 {@link PlanExportFile} 再设头写流，失败还能正常返回 JSON 错误。
 */
@Tag(name = "管理后台 - 方案现场文件下发")
@RestController
@RequestMapping("/saas/plan/export")
@Validated
public class PlanExportController {

    @Resource
    private PlanExportService planExportService;

    @GetMapping("/summary")
    @Operation(summary = "导出统计", description = "导出中心三个卡片上显示的条数")
    @PreAuthorize("@ss.hasPermission('saas:plan:query')")
    public CommonResult<PlanExportSummaryRespVO> summary(
            @Parameter(description = "方案编号") @RequestParam("planId") Long planId) {
        return success(planExportService.summary(planId));
    }

    @GetMapping("/device-list")
    @Operation(summary = "导出设备点位表",
            description = "按房间分组，一个点位一行：房间/点位类型/产品名称/品牌/型号/数量/备注。CSV 带 UTF-8 BOM")
    @PreAuthorize("@ss.hasPermission('saas:plan:export')")
    public void exportDeviceList(
            @Parameter(description = "方案编号") @RequestParam("planId") Long planId,
            @Parameter(description = "格式：csv（默认）或 json") @RequestParam(value = "format", required = false) String format,
            HttpServletResponse response) throws IOException {
        write(response, planExportService.exportDeviceList(planId, format));
    }

    @GetMapping("/commissioning")
    @Operation(summary = "导出调试清单",
            description = "给现场师傅：序号/房间/设备名称/安装位置/点位类型/产品型号/数量/调试状态(空)/备注(空)")
    @PreAuthorize("@ss.hasPermission('saas:plan:export')")
    public void exportCommissioning(
            @Parameter(description = "方案编号") @RequestParam("planId") Long planId,
            @Parameter(description = "格式：csv（默认）或 json") @RequestParam(value = "format", required = false) String format,
            HttpServletResponse response) throws IOException {
        write(response, planExportService.exportCommissioning(planId, format));
    }

    @GetMapping("/ha-config")
    @Operation(summary = "导出 HA 配置片段",
            description = "纯文本 YAML。产品库没有 entity_id 字段，所以只生成按房间分组的 group 骨架，entities 留空")
    @PreAuthorize("@ss.hasPermission('saas:plan:export')")
    public void exportHaConfig(
            @Parameter(description = "方案编号") @RequestParam("planId") Long planId,
            HttpServletResponse response) throws IOException {
        write(response, planExportService.exportHaConfig(planId));
    }

    // ==================== 私有 ====================

    private void write(HttpServletResponse response, PlanExportFile file) throws IOException {
        response.setCharacterEncoding("UTF-8");
        response.setContentType(file.getContentType());
        response.setHeader("Content-Disposition", contentDisposition(file.getFileName()));
        PrintWriter writer = response.getWriter();
        writer.write(file.getContent());
        writer.flush();
    }

    /**
     * 双写 filename / filename*（见类注释）
     *
     * filename* 的值按 RFC 5987 做百分号编码；{@code URLEncoder} 会把空格编成 '+',
     * 而 '+' 在 header 里就是字面加号，文件名会变成「方案+报价」，所以替换回 %20。
     */
    private static String contentDisposition(String fileName) {
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        String asciiFallback = fileName.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
        return "attachment; filename=\"" + asciiFallback + "\"; filename*=UTF-8''" + encoded;
    }

}
