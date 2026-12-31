/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.util.wanshifu;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 万师傅开放平台签名工具。
 *
 * <p>文档：<a href="https://wanshifu-open.apifox.cn/doc-824327">3、API 签名</a>
 *
 * <p>签名规则（文档原文）：
 * 「将业务参数 json 串通过 base64 加密后 + companySecret 得到新的字符串，
 * 最后将字符串进行 md5(32位) 加密，并将所有字符转换为大写。」
 *
 * <p>即：{@code checkData = MD5( base64(businessJson) + companySecret ).toUpperCase()}
 *
 * <p>设计说明：
 * <ul>
 *   <li>不依赖任何 JSON 库——业务 JSON 由调用方序列化好传进来。
 *       这样换 Jackson 版本（本项目是 Jackson 3）或换 fastjson 都不会影响签名逻辑。</li>
 *   <li>只用 JDK 内置的 {@link MessageDigest} 和 {@link Base64}，无第三方依赖。</li>
 * </ul>
 */
public final class WanshifuSignUtils {

    private WanshifuSignUtils() {
    }

    /**
     * 生成 busData：业务参数 JSON 的 Base64（UTF-8，标准 Base64 带 padding）。
     *
     * <p>注意：必须用调用方序列化后的**同一份字符串**去算签名，
     * 不能"签一个 JSON、发另一个 JSON"——字段顺序变了签名就对不上。
     *
     * @param businessJson 业务参数 JSON 字符串
     * @return Base64 编码后的 busData
     */
    public static String buildBusData(String businessJson) {
        if (businessJson == null) {
            throw new IllegalArgumentException("businessJson 不能为 null");
        }
        return Base64.getEncoder().encodeToString(businessJson.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 生成 checkData：{@code MD5(busData + companySecret)} 的 32 位大写十六进制。
     *
     * @param busData       已生成的 busData（不是原始 JSON）
     * @param companySecret 企业密钥，找万师傅对接负责人获取
     * @return 32 位大写 MD5
     */
    public static String buildCheckData(String busData, String companySecret) {
        if (busData == null || companySecret == null) {
            throw new IllegalArgumentException("busData 和 companySecret 不能为 null");
        }
        return md5Upper(busData + companySecret);
    }

    /**
     * 一次生成完整的公共请求参数。
     *
     * <p>返回值字段：{@code busData} / {@code checkData} / {@code licenseId} / {@code timestamp}，
     * 直接作为请求体顶层字段，业务参数放在 {@code busData} 里（不要再平铺）。
     *
     * @param businessJson  业务参数 JSON
     * @param licenseId     商家授权码
     * @param companySecret 企业密钥
     * @return 可直接序列化为请求体的有序 Map
     */
    public static Map<String, Object> buildCommonParams(String businessJson, String licenseId,
                                                        String companySecret) {
        String busData = buildBusData(businessJson);
        Map<String, Object> params = new LinkedHashMap<>(4);
        params.put("busData", busData);
        params.put("checkData", buildCheckData(busData, companySecret));
        params.put("licenseId", licenseId);
        params.put("timestamp", System.currentTimeMillis());
        return params;
    }

    /**
     * MD5 后转 32 位大写十六进制。
     *
     * <p>package-private 便于单测直接验算法本身。
     */
    static String md5Upper(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : digest) {
                // 用 Integer.toHexString 的话 0x0A 会变成 "a" 而不是 "0a"，必须手动补零
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString().toUpperCase();
        } catch (NoSuchAlgorithmException e) {
            // MD5 是 JDK 必备算法，理论上不会走到这里
            throw new IllegalStateException("当前 JVM 不支持 MD5", e);
        }
    }
}
