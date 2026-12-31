/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wanshifu.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 万师傅开放平台配置。
 *
 * <p>密钥获取方式见 https://wanshifu-open.apifox.cn/doc-716793：
 * 向万师傅对接负责人申请，或登录万师傅网站 → 账号安全 → 管理授权 → 新增授权。
 *
 * <p><b>测试环境密钥与生产环境密钥是分开的</b>，不要混用。
 *
 * <p>配置示例（application.yaml）：
 * <pre>
 * wanshifu:
 *   enabled: true
 *   license-id: dWKA1O33
 *   company-secret: 你的企业密钥
 *   # 生产：https://openapi.wanshifu.com/user-open
 *   # 测试：https://openapi.wanshifu.com/pre-release/test/user-order-open-api/user-open
 *   base-url: https://openapi.wanshifu.com/user-open
 *   timeout-seconds: 15
 *   # 回调验签开关：本地/内网调试可关，生产必须开
 *   callback-verify-sign: true
 * </pre>
 */
@Data
@Component
@ConfigurationProperties(prefix = "wanshifu")
public class WanshifuProperties {

    /** 总开关。关掉后所有对外调用直接跳过，不影响本地开发和测试 */
    private Boolean enabled = false;

    /** 商家授权码 */
    private String licenseId;

    /** 企业密钥，用于签名 */
    private String companySecret;

    /** 接口基地址（生产/测试不同） */
    private String baseUrl = "https://openapi.wanshifu.com/user-open";

    /** HTTP 超时秒数。万师傅接口偶发慢，给 15 秒 */
    private Integer timeoutSeconds = 15;

    /** 是否校验回调签名。生产必须 true，否则任何人都能伪造节点推送 */
    private Boolean callbackVerifySign = true;

    /**
     * 配置是否完整可用。
     *
     * <p>缺 licenseId 或 companySecret 时不算 ready —— 提前判断，
     * 别等到真正发请求时才因为签名为空被服务端拒。
     */
    public boolean isReady() {
        return Boolean.TRUE.equals(enabled)
                && licenseId != null && !licenseId.isBlank()
                && companySecret != null && !companySecret.isBlank()
                && baseUrl != null && !baseUrl.isBlank();
    }
}
