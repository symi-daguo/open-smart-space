/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

/**
 * Key 校验入参
 *
 * 这是给「未来的网关」和「自检脚本」用的：网关收到 sk-xxx 后调一次，
 * 拿到机器人账号编号才知道该以谁的身份、按哪份工具白名单执行。
 * 校验失败统一返回 data = null，不返回具体原因 —— 否则就是一个
 * 「这个前缀存在吗 / 这个 key 过期了吗」的探测口子。
 */
@Schema(description = "管理后台 - Agent API Key 校验 Request VO")
@Data
public class AgentKeyVerifyReqVO {

    @Schema(description = "明文 key", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "key 不能为空")
    private String plainKey;

    /**
     * 兼容字段：**已不参与白名单判断**
     *
     * 早期这个接口从请求体读 IP，等于让调用方自己声明「我是 127.0.0.1」，
     * 白名单形同虚设。现在 Controller 一律用 ServletUtils.getClientIP(request)。
     * 字段保留只是为了不破坏老调用方的报文结构。
     */
    @Schema(description = "（已废弃，忽略）调用方 IP，白名单改从连接获取", example = "203.0.113.3",
            deprecated = true)
    @Deprecated
    private String ip;

}
