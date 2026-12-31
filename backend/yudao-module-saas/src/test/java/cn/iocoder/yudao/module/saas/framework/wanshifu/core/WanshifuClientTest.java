/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wanshifu.core;

import cn.iocoder.yudao.module.saas.framework.wanshifu.config.WanshifuProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 万师傅客户端单测。
 *
 * <p>刻意<b>不测真实 HTTP</b>：网络依赖会让测试随机失败，而且没有密钥时打过去也只能拿到
 * userNotFound（见 CHANGELOG 0.1.82 的对照实验，它先查 licenseId 再验签名）。
 * 这里只测「请求体是否构造正确」——这是签名能不能对上的前提，也是唯一能脱离密钥验证的部分。
 * 真实的收发对接放在联调阶段做。
 */
class WanshifuClientTest {

    private static WanshifuProperties readyProps() {
        WanshifuProperties p = new WanshifuProperties();
        p.setEnabled(true);
        p.setLicenseId("dWKA1O33");
        p.setCompanySecret("test-secret-123");
        p.setBaseUrl("https://openapi.wanshifu.com/user-open");
        return p;
    }

    @Test
    @DisplayName("未配置时直接拒绝，不要发出空签名的请求")
    void notReady_throws() {
        WanshifuProperties p = new WanshifuProperties();   // enabled 默认 false
        WanshifuClient client = new WanshifuClient(p);
        assertThrows(IllegalStateException.class, () -> client.buildRequestBody("{}"));

        // 缺 companySecret 也算没配置好
        WanshifuProperties half = readyProps();
        half.setCompanySecret("  ");
        assertThrows(IllegalStateException.class, () -> new WanshifuClient(half).buildRequestBody("{}"));
    }

    @Test
    @DisplayName("isReady：四个必填项齐全才算 ready")
    void isReady() {
        assertTrue(readyProps().isReady());

        WanshifuProperties noLicense = readyProps();
        noLicense.setLicenseId(null);
        assertFalse(noLicense.isReady());

        WanshifuProperties disabled = readyProps();
        disabled.setEnabled(false);
        assertFalse(disabled.isReady());

        WanshifuProperties noUrl = readyProps();
        noUrl.setBaseUrl("");
        assertFalse(noUrl.isReady());
    }

    @Test
    @DisplayName("请求体：5 个公共字段齐全，checkData 是 32 位大写")
    void buildRequestBody_shape() {
        WanshifuClient client = new WanshifuClient(readyProps());
        String bizJson = "{\"reason\":\"test\",\"thirdOrderNo\":\"oss-001\"}";
        Map<String, Object> body = client.buildRequestBody(bizJson);

        assertNotNull(body.get("busData"));
        assertNotNull(body.get("checkData"));
        assertEquals("dWKA1O33", body.get("licenseId"));
        assertTrue(body.containsKey("timestamp"));
        assertEquals("", body.get("childAccount"));

        String check = String.valueOf(body.get("checkData"));
        assertEquals(32, check.length());
        assertEquals(check.toUpperCase(), check);
        assertTrue(check.matches("[0-9A-F]{32}"));
    }

    @Test
    @DisplayName("请求体：busData 必须是业务 JSON 的 Base64（能原样解回）")
    void buildRequestBody_busDataIsBase64OfBusinessJson() {
        WanshifuClient client = new WanshifuClient(readyProps());
        String bizJson = "{\"orderNo\":\"P5151145027\"}";
        Map<String, Object> body = client.buildRequestBody(bizJson);

        String decoded = new String(Base64.getDecoder().decode(String.valueOf(body.get("busData"))),
                java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(bizJson, decoded);
    }

    @Test
    @DisplayName("请求体：checkData 必须等于 MD5(busData + secret) 大写")
    void buildRequestBody_checkDataMatchesFormula() {
        WanshifuProperties props = readyProps();
        WanshifuClient client = new WanshifuClient(props);
        String bizJson = "{\"orderNo\":\"P1\"}";
        Map<String, Object> body = client.buildRequestBody(bizJson);

        String busData = String.valueOf(body.get("busData"));
        String expected = cn.iocoder.yudao.module.saas.util.wanshifu.WanshifuSignUtils
                .buildCheckData(busData, props.getCompanySecret());
        assertEquals(expected, body.get("checkData"));
    }

    @Test
    @DisplayName("isSuccess：retCode=200 才算成功，其它一律失败")
    void isSuccess() {
        WanshifuClient client = new WanshifuClient(readyProps());
        assertTrue(WanshifuClient.isSuccess(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(
                        "{\"retCode\":\"200\",\"retMsg\":\"成功\"}", JsonNode.class)));
        assertFalse(WanshifuClient.isSuccess(
                cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(
                        "{\"retCode\":\"userNotFound\",\"retMsg\":\"找不到\"}", JsonNode.class)));
        assertFalse(WanshifuClient.isSuccess(null));
        // 注意：client 变量没用到只是为了让上面两行的类加载顺序稳定
        assertNotNull(client);
    }
}
