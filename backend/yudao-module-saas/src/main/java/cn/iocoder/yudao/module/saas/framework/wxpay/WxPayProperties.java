/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wxpay;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 微信支付 v3 配置
 *
 * <p><b>本模块只准备接口，不做真机验证</b>（用户明确要求）。配好下面几项即可真实收款：
 * <pre>
 * yudao:
 *   wxpay:
 *     enabled: true
 *     app-id: wx1234567890abcdef
 *     mch-id: 1900000001
 *     serial-no: 商户API证书序列号
 *     private-key-path: /path/apiclient_key.pem   # 商户私钥，绝不入库、绝不写进代码
 *     api-v3-key: 32位APIv3密钥                     # 回调解密用
 *     platform-public-key-path: /path/pub_key.pem  # 平台公钥，回调验签用
 *     notify-url: https://your.domain/admin-api/saas/pay/notify
 * </pre>
 *
 * <p><b>为什么私钥走「路径」而不是直接配内容</b>：私钥贴进配置文件后很容易被一起提交到仓库。
 * 放文件、配路径，权限 600，就不容易跟着代码流出去。
 */
@Data
@Component
@ConfigurationProperties(prefix = "yudao.wxpay")
public class WxPayProperties {

    /** 总开关：没配齐时保持 false，下单接口会直接给出「未配置」的明确提示，而不是抛空指针 */
    private Boolean enabled = false;

    private String appId;
    private String mchId;
    /** 商户 API 证书序列号 */
    private String serialNo;
    /** 商户私钥 PEM 路径（apiclient_key.pem） */
    private String privateKeyPath;
    /** APIv3 密钥，回调解密用 */
    private String apiV3Key;
    /** 微信平台公钥 PEM 路径，回调验签用 */
    private String platformPublicKeyPath;
    /** 回调地址，必须 https 且公网可达 */
    private String notifyUrl;

    /** 是否已配齐必要项 */
    public boolean isReady() {
        return Boolean.TRUE.equals(enabled)
                && notBlank(appId) && notBlank(mchId) && notBlank(serialNo)
                && notBlank(privateKeyPath) && notBlank(notifyUrl);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
