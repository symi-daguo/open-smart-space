/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客户分享链接（POST /saas/plan/agent/share 的返回）
 *
 * <p>三条链接对应三种交付物：
 * <ul>
 *   <li>{@code viewerUrl}：客户手机/微信里打开的交互演示页（2D + 3D + 场景）</li>
 *   <li>{@code deckUrl}：纵向排开的交付册页面</li>
 *   <li>{@code pptxUrl}：可编辑 PPTX 下载（7 页，免登录）</li>
 * </ul>
 *
 * <p>{@code warning} 只在 {@code yudao.web-url} 没配时出现 —— 那时前两条是相对路径，
 * 客户从聊天窗口点开会缺域名。这不是错误（本机/内网访问正常），但必须让调用方知道。
 */
@Schema(description = "管理后台 - Agent 客户分享链接")
@Data
public class PlanAgentShareRespVO {

    @Schema(description = "分享令牌（32 位 base62）")
    private String token;

    @Schema(description = "交互演示页地址")
    private String viewerUrl;

    @Schema(description = "交付册页面地址")
    private String deckUrl;

    @Schema(description = "PPTX 下载地址（免登录）")
    private String pptxUrl;

    @Schema(description = "过期时间；null = 长期有效")
    private LocalDateTime expireTime;

    @Schema(description = "提示信息：未配置 yudao.web-url 时为「链接为相对路径」；正常为 null")
    private String warning;
}
