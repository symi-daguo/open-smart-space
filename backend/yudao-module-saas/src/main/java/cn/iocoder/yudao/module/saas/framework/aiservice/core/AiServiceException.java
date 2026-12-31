/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.aiservice.core;

/**
 * A 侧 AI 服务调用异常（网络 / 鉴权 / 业务错误）。
 *
 * <p>消息只保留对排查有帮助的状态与上游提示，不携带 API Key、请求原文或响应全文。
 */
public class AiServiceException extends RuntimeException {

    public AiServiceException(String message) {
        super(message);
    }

    public AiServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
