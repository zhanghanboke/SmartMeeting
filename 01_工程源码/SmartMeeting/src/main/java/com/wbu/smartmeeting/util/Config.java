package com.wbu.smartmeeting.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

/**
 * 三级配置加载（02_系统架构设计.md §4.5 / 00b 裁决 A17）。
 *
 * <p>加载顺序（后者覆盖前者）：
 * <ol>
 *   <li>classpath:/config.properties（入库模板，db.password 留空）</li>
 *   <li>工作目录 ./config.local.properties（找不到则再找 classpath:/config.local.properties）</li>
 *   <li>系统属性 -Dsm.键名（如 {@code -Dsm.db.password=xxx}、{@code -Dsm.whisper.provider=mock}）</li>
 * </ol>
 * 全部为静态访问（{@code Config.get("db.url")}），首次访问自动加载，可 {@link #reload()} 或 {@link #set} 覆盖（测试用）。</p>
 */
public final class Config {

    /** 本机覆盖文件名（不进 Git）。 */
    public static final String LOCAL_FILE_NAME = "config.local.properties";

    /** 系统属性前缀：-Dsm.db.password=xxx -> 键 db.password。 */
    public static final String SYS_PREFIX = "sm.";

    private static final Properties PROPS = new Properties();
    private static final List<String> SOURCES = new ArrayList<>();
    private static final Object LOCK = new Object();

    static {
        reload();
    }

    private Config() {
    }

    /** 重新按“默认 -> local -> -Dsm.*”顺序加载配置。 */
    public static void reload() {
        synchronized (LOCK) {
            PROPS.clear();
            SOURCES.clear();

            // 1. classpath 默认模板
            loadClasspath("/config.properties", true);

            // 2. 工作目录 config.local.properties（优先文件系统，再 classpath）
            boolean localLoaded = false;
            Path local = Paths.get(LOCAL_FILE_NAME);
            if (Files.isRegularFile(local)) {
                try (Reader reader = Files.newBufferedReader(local, StandardCharsets.UTF_8)) {
                    PROPS.load(reader);
                    SOURCES.add("file:" + local.toAbsolutePath());
                    localLoaded = true;
                } catch (IOException e) {
                    System.err.println("[Config] 读取 " + local.toAbsolutePath() + " 失败：" + e.getMessage());
                }
            }
            if (!localLoaded) {
                loadClasspath("/config.local.properties", false);
            }

            // 3. -Dsm.xxx 覆盖（已存在的键先覆盖，再补未声明的键）
            for (String key : new ArrayList<>(PROPS.stringPropertyNames())) {
                String override = System.getProperty(SYS_PREFIX + key);
                if (override != null) {
                    PROPS.setProperty(key, override);
                }
            }
            for (String sysKey : System.getProperties().stringPropertyNames()) {
                if (sysKey.startsWith(SYS_PREFIX)) {
                    String key = sysKey.substring(SYS_PREFIX.length());
                    PROPS.setProperty(key, System.getProperty(sysKey));
                }
            }
        }
    }

    private static void loadClasspath(String resource, boolean required) {
        try (InputStream in = Config.class.getResourceAsStream(resource)) {
            if (in == null) {
                if (required) {
                    System.err.println("[Config] classpath 缺少 " + resource + "，将使用代码内默认值");
                }
                return;
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                PROPS.load(reader);
                SOURCES.add("classpath:" + resource);
            }
        } catch (IOException e) {
            System.err.println("[Config] 读取 classpath:" + resource + " 失败：" + e.getMessage());
        }
    }

    /** 测试/工具用：内存覆盖某个键（不落盘）。 */
    public static void set(String key, String value) {
        synchronized (LOCK) {
            if (value == null) {
                PROPS.remove(key);
            } else {
                PROPS.setProperty(key, value);
            }
        }
    }

    /** 原始值（可能为 null）。 */
    public static String get(String key) {
        String v = PROPS.getProperty(key);
        return v == null ? null : v.trim();
    }

    /** 取值，缺失或空串时返回默认值。 */
    public static String get(String key, String defaultValue) {
        String v = get(key);
        return (v == null || v.isEmpty()) ? defaultValue : v;
    }

    public static int getInt(String key, int defaultValue) {
        String v = get(key);
        if (v == null || v.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static long getLong(String key, long defaultValue) {
        String v = get(key);
        if (v == null || v.isEmpty()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static boolean getBool(String key, boolean defaultValue) {
        String v = get(key);
        if (v == null || v.isEmpty()) {
            return defaultValue;
        }
        String s = v.trim().toLowerCase();
        return "true".equals(s) || "1".equals(s) || "yes".equals(s) || "on".equals(s);
    }

    /** 已加载的配置来源（排查“为什么密码没生效”用）。 */
    public static List<String> sources() {
        return Collections.unmodifiableList(new ArrayList<>(SOURCES));
    }

    /** 全部键（不含值，避免把密码打进日志）。 */
    public static List<String> keys() {
        List<String> list = new ArrayList<>(PROPS.stringPropertyNames());
        Collections.sort(list);
        return list;
    }

    /** 生成不含敏感值的配置摘要（启动日志用）。 */
    public static String describeMasked() {
        StringBuilder sb = new StringBuilder("sources=").append(SOURCES);
        for (String key : keys()) {
            boolean secret = key.toLowerCase().contains("password") || key.toLowerCase().contains("apikey");
            if (secret) {
                String v = get(key);
                sb.append(", ").append(key).append("=").append(v == null || v.isEmpty() ? "(空)" : "******");
            }
        }
        return sb.toString();
    }
}
