package com.wbu.smartmeeting.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PasswordUtil 单元测试：已知向量（与 MySQL {@code SHA2(CONCAT(salt, 明文), 256)} 同口径）+ 盐/校验行为。
 */
class PasswordUtilTest {

    /** 已知向量 1：salt=00112233445566778899aabbccddeeff, raw=Demo1234（由 Python hashlib 独立计算）。 */
    private static final String SALT_VECTOR = "00112233445566778899aabbccddeeff";
    private static final String HASH_VECTOR = "ea3eeb6ba854503c1286b4548b2edc4605958561481ff205e40bd365ec913816";

    /** 已知向量 2：建库脚本种子账号 demo01 的真实盐与哈希（MySQL SHA2 生成，与 Java 侧必须一致）。 */
    private static final String SALT_SEED = "a3f1c9e2b7d44506a8c2e1f0b9d34761";
    private static final String HASH_SEED = "d77a4157cb3b1c497d0d12d4c958e9b4178e41c93a59abaa13d783cb53fb9814";

    @Test
    @DisplayName("hash：已知向量 hex(SHA-256(salt+明文)) 计算正确")
    void hashMatchesKnownVector() {
        assertEquals(HASH_VECTOR, PasswordUtil.hash("Demo1234", SALT_VECTOR));
        assertEquals(HASH_SEED, PasswordUtil.hash("Demo1234", SALT_SEED));
    }

    @Test
    @DisplayName("hash：结果固定为 64 位小写 hex")
    void hashIs64LowerHex() {
        String hash = PasswordUtil.hash("Abcd1234", PasswordUtil.newSalt());
        assertEquals(64, hash.length());
        assertTrue(hash.matches("^[0-9a-f]{64}$"), "哈希应为 64 位小写十六进制：" + hash);
    }

    @Test
    @DisplayName("newSalt：16 字节随机盐 -> 32 位小写 hex，且两次不同")
    void newSaltIs32Hex() {
        String s1 = PasswordUtil.newSalt();
        String s2 = PasswordUtil.newSalt();
        assertEquals(32, s1.length());
        assertTrue(s1.matches("^[0-9a-f]{32}$"), "盐应为 32 位小写十六进制：" + s1);
        assertNotEquals(s1, s2, "两次生成的盐不应相同");
    }

    @Test
    @DisplayName("verify：正确密码通过、错误密码拒绝、大小写敏感")
    void verifyWorks() {
        String salt = PasswordUtil.newSalt();
        String hash = PasswordUtil.hash("Demo1234", salt);
        assertTrue(PasswordUtil.verify("Demo1234", salt, hash));
        assertFalse(PasswordUtil.verify("Demo1235", salt, hash));
        assertFalse(PasswordUtil.verify("demo1234", salt, hash));
        assertFalse(PasswordUtil.verify("", salt, hash));
        assertFalse(PasswordUtil.verify(null, salt, hash));
        assertFalse(PasswordUtil.verify("Demo1234", salt, null));
        assertFalse(PasswordUtil.verify("Demo1234", "另一个盐", hash));
    }

    @Test
    @DisplayName("verify：兼容数据库里大写十六进制的哈希（大小写不敏感比对）")
    void verifyAcceptsUpperCaseHash() {
        String salt = PasswordUtil.newSalt();
        String hash = PasswordUtil.hash("Demo1234", salt);
        assertTrue(PasswordUtil.verify("Demo1234", salt, hash.toUpperCase()));
    }

    @Test
    @DisplayName("constantTimeEquals：不同长度直接 false")
    void constantTimeEquals() {
        assertTrue(PasswordUtil.constantTimeEquals("abc", "abc"));
        assertFalse(PasswordUtil.constantTimeEquals("abc", "abcd"));
        assertFalse(PasswordUtil.constantTimeEquals(null, "abc"));
    }
}
