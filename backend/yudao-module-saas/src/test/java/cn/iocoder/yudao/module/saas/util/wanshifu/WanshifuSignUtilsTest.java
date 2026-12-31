/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.util.wanshifu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 万师傅签名工具单测。
 *
 * <p>验证策略（三重，任一不过就说明实现和文档不一致）：
 * <ol>
 *   <li><b>文档示例</b>：文档给的 busData 示例，正反向都要对得上；</li>
 *   <li><b>MD5 标准向量</b>：用公开的 MD5 测试向量验证摘要实现本身没错
 *       （补零、大小写这类细节最容易错）；</li>
 *   <li><b>与独立实现交叉验证</b>：checkData 的期望值由 Python 独立算出
 *       （{@code hashlib.md5((busData+secret).encode()).hexdigest().upper()}），
 *       两边一致才说明 Java 实现没跑偏。</li>
 * </ol>
 *
 * <p>注意：真实的 licenseId / companySecret 由万师傅商务下发，
 * 这里用固定假密钥验证**算法**，不验证**权限**。
 */
class WanshifuSignUtilsTest {

    /**
     * 文档「订单关闭接口」给的业务参数：
     * {"reason":"no reason","thirdOrderNo":"aqeryest500001"}
     */
    private static final String DOC_BUSINESS_JSON =
            "{\"reason\":\"no reason\",\"thirdOrderNo\":\"aqeryest500001\"}";

    /** 文档给的 busData（同一段 JSON 的 Base64） */
    private static final String DOC_BUS_DATA =
            "eyJyZWFzb24iOiJubyByZWFzb24iLCJ0aGlyZE9yZGVyTm8iOiJhcWVyeWVzdDUwMDAwMSJ9";

    @Test
    @DisplayName("buildBusData：与文档示例逐字符一致")
    void buildBusData_matchesDocExample() {
        assertEquals(DOC_BUS_DATA, WanshifuSignUtils.buildBusData(DOC_BUSINESS_JSON));
    }

    @Test
    @DisplayName("buildBusData：Base64 能解回原 JSON（UTF-8 无损）")
    void buildBusData_roundTrip() {
        String busData = WanshifuSignUtils.buildBusData(DOC_BUSINESS_JSON);
        String decoded = new String(java.util.Base64.getDecoder().decode(busData),
                java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(DOC_BUSINESS_JSON, decoded);
    }

    @Test
    @DisplayName("buildBusData：中文不乱码（万师傅地址字段会有中文）")
    void buildBusData_chineseSafe() {
        String json = "{\"address\":\"大锅小区 3 栋 1801\"}";
        String busData = WanshifuSignUtils.buildBusData(json);
        String decoded = new String(java.util.Base64.getDecoder().decode(busData),
                java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(json, decoded);
    }

    @Test
    @DisplayName("md5Upper：标准测试向量 MD5(\"abc\")")
    void md5Upper_standardVector() {
        // 公开的 MD5 测试向量；这一条同时卡住「补零」和「转大写」两个细节
        assertEquals("900150983CD24FB0D6963F7D28E17F72", WanshifuSignUtils.md5Upper("abc"));
    }

    @Test
    @DisplayName("md5Upper：结果是 32 位且全大写")
    void md5Upper_format() {
        String sign = WanshifuSignUtils.md5Upper("anything");
        assertEquals(32, sign.length());
        assertEquals(sign.toUpperCase(), sign);
        assertTrue(sign.matches("[0-9A-F]{32}"), "必须是 0-9A-F 的 32 位");
    }

    /**
     * 与 Python 独立实现交叉验证。
     *
     * <p>期望值计算方式（Python）：
     * <pre>
     * import hashlib
     * bus = "eyJyZWFzb24iOiJubyByZWFzb24iLCJ0aGlyZE9yZGVyTm8iOiJhcWVyeWVzdDUwMDAwMSJ9"
     * hashlib.md5((bus + "test-secret-123").encode()).hexdigest().upper()
     * </pre>
     */
    @Test
    @DisplayName("buildCheckData：与 Python hashlib 结果一致")
    void buildCheckData_matchesPython() {
        // 该常量由上面的 Python 片段独立算出，不是手工敲的
        String expected = "FA617AB3B2386A9A02B7DFC7B86F7E1C";
        String actual = WanshifuSignUtils.buildCheckData(DOC_BUS_DATA, "test-secret-123");
        assertEquals(expected, actual,
                "如果这条失败，先检查 Java 侧的拼接顺序是不是 busData + secret（不是 secret + busData）");
    }

    @Test
    @DisplayName("buildCommonParams：四个公共字段齐全，timestamp 是毫秒")
    void buildCommonParams_shape() {
        long before = System.currentTimeMillis();
        Map<String, Object> params = WanshifuSignUtils.buildCommonParams(
                DOC_BUSINESS_JSON, "dWKA1O33", "test-secret-123");
        long after = System.currentTimeMillis();

        assertEquals(DOC_BUS_DATA, params.get("busData"));
        assertEquals("dWKA1O33", params.get("licenseId"));
        assertNotNull(params.get("checkData"));

        long ts = ((Number) params.get("timestamp")).longValue();
        assertTrue(ts >= before && ts <= after, "timestamp 必须是毫秒级当前时间");
        // 13 位是毫秒的特征（秒级只有 10 位，前端常见坑）
        assertEquals(13, String.valueOf(ts).length());
    }

    @Test
    @DisplayName("参数防御：null 直接抛 IllegalArgumentException")
    void nullSafety() {
        assertThrows(IllegalArgumentException.class, () -> WanshifuSignUtils.buildBusData(null));
        assertThrows(IllegalArgumentException.class, () -> WanshifuSignUtils.buildCheckData(null, "s"));
        assertThrows(IllegalArgumentException.class, () -> WanshifuSignUtils.buildCheckData("b", null));
    }
}
