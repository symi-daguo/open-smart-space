/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.typehandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 敏感字段加密的单元测试：格式、往返、存量明文兼容、幂等。
 *
 * <p>不连 DB —— TypeHandler 的 SQL 绑定由 MyBatis 负责，
 * 这里只验证真正容易写错的部分：加解密本身与「旧明文不能读崩」。
 */
public class EncryptedStringTypeHandlerTest {

    @BeforeAll
    static void setUp() throws Exception {
        System.setProperty("saas.secret.key", "unit-test-secret-key");
        // 静态缓存可能被其它用例提前初始化，清掉保证用本用例的密钥
        Field field = EncryptedStringTypeHandler.class.getDeclaredField("cachedKey");
        field.setAccessible(true);
        field.set(null, null);
    }

    @Test
    void 加密后带版本前缀且不等于明文() {
        String cipher = EncryptedStringTypeHandler.encrypt("test-api-key-placeholder");
        assertTrue(cipher.startsWith(EncryptedStringTypeHandler.PREFIX));
        assertNotEquals("test-api-key-placeholder", cipher);
    }

    @Test
    void 加密解密可往返() {
        String plain = "sk-中文密钥-!@#$%^&*()_+";
        String cipher = EncryptedStringTypeHandler.encrypt(plain);
        assertEquals(plain, EncryptedStringTypeHandler.decrypt(cipher));
    }

    @Test
    void 历史明文原样返回_避免上线读崩() {
        assertEquals("legacy-plain-key", EncryptedStringTypeHandler.decrypt("legacy-plain-key"));
        assertNull(EncryptedStringTypeHandler.decrypt(null));
        assertEquals("", EncryptedStringTypeHandler.decrypt(""));
    }

    @Test
    void 重复加密幂等() {
        String cipher = EncryptedStringTypeHandler.encrypt("sk-abc");
        assertEquals(cipher, EncryptedStringTypeHandler.encrypt(cipher));
    }

    @Test
    void 每次加密使用不同IV() {
        String first = EncryptedStringTypeHandler.encrypt("sk-same");
        String second = EncryptedStringTypeHandler.encrypt("sk-same");
        assertNotEquals(first, second, "相同明文必须产生不同密文，否则能看出两行是不是同一个 key");
        assertEquals("sk-same", EncryptedStringTypeHandler.decrypt(first));
        assertEquals("sk-same", EncryptedStringTypeHandler.decrypt(second));
    }
}
