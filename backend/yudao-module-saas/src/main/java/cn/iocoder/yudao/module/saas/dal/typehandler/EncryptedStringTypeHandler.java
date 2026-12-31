/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.typehandler;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 敏感字符串入库加密（AES-256-GCM）。
 *
 * <p>为什么用 TypeHandler 而不是在每个 Service 里手工加解密：
 * api_key 的读写散落在模型配置、向量化配置、品牌知识库等多个入口，
 * 逐个改容易漏；挂在 DO 字段上可以保证「写库必加密、读库必解密」，
 * 业务代码拿到的仍是明文，接口掩码逻辑完全不用动。
 *
 * <p>存量兼容：旧数据是明文。解密时没有 {@link #PREFIX} 前缀就原样返回，
 * 所以上线不会因为旧行读不出来而 500；迁移工具会逐步把旧行加密。
 * 加密时如果已经带前缀则跳过，保证幂等（迁移可重复跑）。
 *
 * <p>密钥优先级：{@code -Dsaas.secret.key} → 环境变量 {@code SAAS_SECRET_KEY}
 * → 环境变量 {@code HA_TOKEN_KEY} → {@code mybatis-plus.encryptor.password}。
 * 用 SHA-256 派生 32 字节密钥，因此配置里不必是固定长度。
 */
@Slf4j
public class EncryptedStringTypeHandler extends BaseTypeHandler<String> {

    /** 版本前缀：为将来换算法/换密钥留出识别位，也用于区分「已加密」和「历史明文」 */
    public static final String PREFIX = "enc:v1:";

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String ALGORITHM = "AES";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] AAD = "saas-agent-secret".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile SecretKeySpec cachedKey;

    @Override
    public void setNonNullParameter(java.sql.PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws java.sql.SQLException {
        ps.setString(i, encrypt(parameter));
    }

    @Override
    public String getNullableResult(java.sql.ResultSet rs, String columnName) throws java.sql.SQLException {
        return decrypt(rs.getString(columnName));
    }

    @Override
    public String getNullableResult(java.sql.ResultSet rs, int columnIndex) throws java.sql.SQLException {
        return decrypt(rs.getString(columnIndex));
    }

    @Override
    public String getNullableResult(java.sql.CallableStatement cs, int columnIndex) throws java.sql.SQLException {
        return decrypt(cs.getString(columnIndex));
    }

    /**
     * 加密。空值、已加密的值原样返回。
     *
     * <p>公开成 static 是为了迁移工具能直接复用同一套格式，避免两份实现漂移。
     */
    public static String encrypt(String raw) {
        if (StrUtil.isBlank(raw) || raw.startsWith(PREFIX)) {
            return raw;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(AAD);
            byte[] cipherText = cipher.doFinal(raw.getBytes(StandardCharsets.UTF_8));

            byte[] payload = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(cipherText, 0, payload, iv.length, cipherText.length);
            return PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (Exception e) {
            // 加密失败不能静默落明文——这会把「密钥配错」变成「明文泄露」。
            throw new IllegalStateException("敏感字段加密失败", e);
        }
    }

    /**
     * 解密。空值、历史明文原样返回；密文损坏/密钥不匹配时返回 null 并告警。
     *
     * <p>返回 null 而不是抛异常：一张配置表里某行密文坏了，不应该让整个页面 500。
     * 调用方会按「未配置 api_key」处理，属于可观测的降级。
     */
    public static String decrypt(String stored) {
        if (StrUtil.isBlank(stored) || !stored.startsWith(PREFIX)) {
            return stored;
        }
        try {
            byte[] payload = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (payload.length <= IV_LENGTH) {
                return null;
            }
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(payload, 0, iv, 0, IV_LENGTH);
            byte[] cipherText = new byte[payload.length - IV_LENGTH];
            System.arraycopy(payload, IV_LENGTH, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(AAD);
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("[decrypt][敏感字段解密失败，可能是密钥变更或密文损坏，按未配置处理]");
            return null;
        }
    }

    private static SecretKeySpec key() throws Exception {
        SecretKeySpec key = cachedKey;
        if (key != null) {
            return key;
        }
        synchronized (EncryptedStringTypeHandler.class) {
            if (cachedKey == null) {
                String secret = firstNonBlank(
                        System.getProperty("saas.secret.key"),
                        System.getenv("SAAS_SECRET_KEY"),
                        System.getenv("HA_TOKEN_KEY"),
                        springProperty("mybatis-plus.encryptor.password"));
                if (StrUtil.isBlank(secret)) {
                    throw new IllegalStateException(
                            "未配置敏感字段加密密钥：请设置 SAAS_SECRET_KEY 或 HA_TOKEN_KEY");
                }
                byte[] digest = MessageDigest.getInstance("SHA-256")
                        .digest(secret.getBytes(StandardCharsets.UTF_8));
                cachedKey = new SecretKeySpec(digest, ALGORITHM);
            }
            return cachedKey;
        }
    }

    private static String springProperty(String name) {
        try {
            return SpringUtil.getProperty(name);
        } catch (Exception e) {
            return null;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }
}
