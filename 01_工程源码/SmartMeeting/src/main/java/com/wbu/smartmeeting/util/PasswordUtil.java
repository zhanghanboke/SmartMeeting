package com.wbu.smartmeeting.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * 密码工具（02_系统架构设计.md §9 / 03_建表契约 §2.1）。
 *
 * <p>口径（必须与建库脚本 {@code SHA2(CONCAT(salt, 明文), 256)} 一致）：
 * <ul>
 *   <li>salt = 16 字节 SecureRandom 的十六进制小写串（32 位 hex）</li>
 *   <li>password_hash = hex(SHA-256(salt + 明文密码))（64 位 hex 小写）</li>
 *   <li>比较用 {@link MessageDigest#isEqual} 常量时间比较，防时序侧信道</li>
 * </ul>
 * 明文密码不落库、不打日志。</p>
 */
public final class PasswordUtil {

    /** 盐字节数（16 字节 -> 32 位 hex）。 */
    public static final int SALT_BYTES = 16;

    /** 盐的十六进制长度。 */
    public static final int SALT_HEX_LENGTH = SALT_BYTES * 2;

    /** 哈希十六进制长度。 */
    public static final int HASH_HEX_LENGTH = 64;

    private static final char[] HEX = "0123456789abcdef".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    /** 生成 16 字节随机盐，返回 32 位小写 hex。 */
    public static String newSalt() {
        byte[] bytes = new byte[SALT_BYTES];
        RANDOM.nextBytes(bytes);
        return toHex(bytes);
    }

    /**
     * 计算密码哈希：{@code hex(SHA-256(salt + rawPassword))}，64 位小写 hex。
     *
     * @param rawPassword 明文密码
     * @param salt        32 位 hex 盐
     */
    public static String hash(String rawPassword, String salt) {
        if (rawPassword == null || salt == null) {
            throw new IllegalArgumentException("明文密码与盐都不能为空");
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes(StandardCharsets.UTF_8));
            md.update(rawPassword.getBytes(StandardCharsets.UTF_8));
            return toHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            // JDK 必须提供 SHA-256；走到这里属于运行环境损坏
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
        }
    }

    /**
     * 校验明文密码是否匹配已存哈希（常量时间比较）。
     */
    public static boolean verify(String rawPassword, String salt, String expectedHash) {
        if (rawPassword == null || salt == null || expectedHash == null) {
            return false;
        }
        String actual = hash(rawPassword, salt);
        return constantTimeEquals(actual, expectedHash.trim().toLowerCase());
    }

    /** 常量时间比较（长度不同直接 false）。 */
    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    /** 字节数组转小写十六进制串。 */
    public static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }

    /** 小写十六进制串转字节数组（长度非法返回 null）。 */
    public static byte[] fromHex(String hex) {
        if (hex == null) {
            return null;
        }
        try {
            return HexFormat.of().parseHex(hex);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
