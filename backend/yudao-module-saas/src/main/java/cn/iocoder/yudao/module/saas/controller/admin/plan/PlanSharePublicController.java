/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareActivityReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlRespVO;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptSubmitReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptSubmitRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareSnapshotReqVO;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareActivityService;
import cn.iocoder.yudao.module.saas.service.plan.PlanSharePptxService;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareReceiptService;
import cn.iocoder.yudao.module.saas.service.plan.PlanShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 客户分享页数据（免登录）
 *
 * <p><b>为什么是 {@code @PermitAll}</b>：点开链接的人是客户，没有后台账号，
 * 也不该为了看一眼方案去注册。鉴权全部压在 token 上（32 位 SecureRandom）。
 *
 * <p><b>这个接口是外部可达的，改它之前想清楚三件事</b>：
 * <ol>
 *   <li>返回体里不能出现价格 / 成本 / 内部备注 —— 裁剪在
 *       {@code PlanShareDataBuilder#stripPrices}</li>
 *   <li>不能接受任何「按 id 查」的参数。只认 token，否则把 planId 改成别人的就能看别家方案</li>
 *   <li>错误信息不要说「token 不存在」还是「方案不存在」—— 统一口径，
 *       否则可以拿它探测哪些 token 有效</li>
 * </ol>
 */
@Tag(name = "客户分享页 - 方案数据（免登录）")
@RestController
@RequestMapping("/saas/plan/share/public")
@Validated
@PermitAll
public class PlanSharePublicController {

    @Resource
    private PlanShareService planShareService;
    @Resource
    private PlanSharePptxService planSharePptxService;
    @Resource
    private PlanShareReceiptService planShareReceiptService;
    @Resource
    private PlanShareActivityService planShareActivityService;

    private static final String PPTX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.presentationml.presentation";

    /** 并发闸门拒绝时给的 HTTP 状态码 */
    private static final int TOO_MANY_REQUESTS = HttpStatus.TOO_MANY_REQUESTS.value();

    /**
     * 客户在分享页上操作设备（开关灯 / 开关窗帘 / 调空调）
     *
     * <p>免登录，授权完全由 URL 里的 token 承担：
     * token 有效 + 未撤销 + 未过期 + 这条分享开启了设备操作。
     * 任何一条不满足都是明确的中文提示，不给客户看「系统异常」。
     */
    @PutMapping("/{token}/control")
    @Operation(summary = "分享页设备控制", description = "客户直接操作设备，免登录")
    public CommonResult<PlanItemControlRespVO> control(
            @PathVariable("token") String token,
            @RequestBody PlanItemControlReqVO reqVO) {
        return success(planShareService.controlByToken(token, reqVO));
    }

    @GetMapping("/{token}")
    @Operation(summary = "凭 token 取方案数据",
            description = "已剥离价格；只返回本方案能演示的场景")
    @Parameter(name = "token", description = "分享令牌", required = true)
    public CommonResult<PlanSharePublicRespVO> get(@PathVariable("token") String token) {
        return success(planShareService.getPublicData(token));
    }

    /**
     * 客户在分享页提交回执（确认方案 / 有疑问 / 想调整方案 / 预约沟通）
     *
     * <p>免登录，授权同样只认 URL 里的 token（未撤销 + 未过期）；
     * 独立限流（10 次/分钟/IP），响应只回执类型 / 时间 / 确认状态，不回传联系方式或 IP。
     * 提交后的回执在管理端「分享给客户」弹窗可见，并可通过 MCP 工具
     * {@code plan.share.receipt.list} / {@code plan.share.receipt.stats} 供企业工作台 / Hermes 拉取。
     */
    @PostMapping("/{token}/receipt")
    @Operation(summary = "提交客户回执", description = "客户在分享页确认方案 / 留疑问 / 预约沟通，免登录，凭 token 授权")
    @Parameter(name = "token", description = "分享令牌", required = true)
    public CommonResult<PlanShareReceiptSubmitRespVO> submitReceipt(
            @PathVariable("token") String token,
            @Valid @RequestBody PlanShareReceiptSubmitReqVO reqVO) {
        return success(planShareReceiptService.submitByToken(token, reqVO));
    }

    /**
     * 客户在分享页上报活动轨迹（翻页 / 停留）
     *
     * <p>免登录，授权只认 token；独立限流（120 次/分钟/IP，前缀 act:）。
     * 打开 / 回执 / 设备操作由各自链路内部记录，不走这个上报口。
     */
    @PostMapping("/{token}/activity")
    @Operation(summary = "上报分享页活动", description = "翻页 / 停留轨迹上报，免登录，凭 token 授权")
    @Parameter(name = "token", description = "分享令牌", required = true)
    public CommonResult<Boolean> reportActivity(
            @PathVariable("token") String token,
            @Valid @RequestBody PlanShareActivityReqVO reqVO) {
        planShareActivityService.recordPublicActivity(token, reqVO);
        return success(true);
    }

    /**
     * 凭 token 导出可编辑的 7 页 PPTX 演示册（免登录）
     *
     * <p>授权与取数完全复用 {@link PlanShareService#getPublicData}：token 不存在、
     * 已撤销、已过期、被限流都会在那一步抛异常，此时还没有向 response 写过一个字节，
     * 全局异常处理器能正常返回 CommonResult 错误体，不会给出半截 pptx 文件。
     *
     * <p>不接收 planId 之类的参数，只认路径里的 token —— 改 id 读别家方案的口子在这里不存在。
     */
    @GetMapping("/{token}/pptx")
    @Operation(summary = "导出演示册 PPTX", description = "凭 token 导出 7 页可编辑 PowerPoint，数据仅限该 token 对应方案")
    @Parameter(name = "token", description = "分享令牌", required = true)
    public void exportPptx(@PathVariable("token") String token,
                           HttpServletResponse response) throws IOException {
        doExportPptx(planShareService.getPublicData(token), null, response);
    }

    /**
     * 导出 PPTX，并附带前端当前 3D 实时画面快照（JPEG/PNG data URL）
     *
     * <p>快照只用于第 3 页静态图；服务端严格校验格式/大小/像素尺寸，不合规直接 400，
     * 不会把未知二进制写入 PPTX。其余授权、限流、价格剥离完全复用 GET 导出。
     */
    @PostMapping("/{token}/pptx")
    @Operation(summary = "导出演示册 PPTX（含 3D 快照）", description = "凭 token 导出 7 页可编辑 PowerPoint，第 3 页可带实时 3D 画面快照")
    @Parameter(name = "token", description = "分享令牌", required = true)
    public void exportPptxWithSnapshot(@PathVariable("token") String token,
                                       @RequestBody(required = false) PlanShareSnapshotReqVO reqVO,
                                       HttpServletResponse response) throws IOException {
        PlanSharePublicRespVO data = planShareService.getPublicData(token);
        byte[] snapshot = null;
        if (reqVO != null && StringUtils.hasText(reqVO.getSnapshot())) {
            try {
                snapshot = PlanSharePptxService.decodeSnapshot(reqVO.getSnapshot());
            } catch (IllegalArgumentException e) {
                writeError(response, HttpStatus.BAD_REQUEST.value(), e.getMessage());
                return;
            }
        }
        doExportPptx(data, snapshot, response);
    }

    /** 已取到分享数据的导出路径：避免 POST 场景重复调用 getPublicData（重复限流计数与访问计数） */
    private void doExportPptx(PlanSharePublicRespVO data, byte[] snapshot, HttpServletResponse response) throws IOException {
        byte[] pptx;
        try {
            pptx = planSharePptxService.generate(data, snapshot);
        } catch (PlanSharePptxService.PptxBusyException busy) {
            /*
             * 并发闸门拒绝（同机已在生成 2 份）不是「系统异常」，是「稍后再来」。
             * 这个接口直接写二进制字节流，不能交给全局异常处理器（那会返回 JSON 被当成 pptx），
             * 所以在这里自己写 429 + 和全局一致的结构 {code,msg}。
             * 此时还没往 response 写过任何字节，改状态码是安全的。
             */
            writeError(response, TOO_MANY_REQUESTS, busy.getMessage());
            return;
        }

        String planName = data.getPlan() == null ? null : data.getPlan().getPlanName();
        String fileName = (StringUtils.hasText(planName) ? planName.trim() : "方案演示册")
                .replaceAll("[\\\\/:*?\"<>|\\s]+", "-") + "-演示册.pptx";

        response.setContentType(PPTX_CONTENT_TYPE);
        response.setContentLength(pptx.length);
        response.setHeader("Content-Disposition", contentDisposition(fileName));
        response.getOutputStream().write(pptx);
        response.flushBuffer();
    }

    /** 429/400 + 中文提示；结构与 {@link CommonResult} 保持一致，前端/客户都能读懂 */
    private static void writeError(HttpServletResponse response, int code, String msg) throws IOException {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JsonUtils.toJsonString(CommonResult.error(code, msg)));
        response.flushBuffer();
    }

    /** 中文文件名双写：ASCII 兜底 + RFC 5987 的 UTF-8，写法同 PlanExportController */
    private static String contentDisposition(String fileName) {
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        String asciiFallback = fileName.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
        return "attachment; filename=\"" + asciiFallback + "\"; filename*=UTF-8''" + encoded;
    }
}
