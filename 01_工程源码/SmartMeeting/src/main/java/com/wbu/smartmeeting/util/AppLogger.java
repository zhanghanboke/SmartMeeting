package com.wbu.smartmeeting.util;

import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;

/**
 * 日志门面（java.util.logging）。
 *
 * <p>首次使用本类时：创建数据目录并读取 classpath:/logging.properties
 * （控制台 + logs/smartmeeting.log，UTF-8，5MB×3 滚动）。读取失败退化为 JUL 默认配置，不影响业务。</p>
 *
 * <p>约定：不打印密码明文、不打印转写正文；按模块取 logger：{@code AppLogger.getLogger("dao")}。</p>
 */
public final class AppLogger {

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

    static {
        init();
    }

    private AppLogger() {
    }

    private static void init() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        try {
            FileUtil.initDirs();
            LogManager logManager = LogManager.getLogManager();
            try (InputStream in = AppLogger.class.getResourceAsStream("/logging.properties")) {
                if (in != null) {
                    logManager.readConfiguration(in);
                }
            }
        } catch (Exception e) {
            // 日志系统自身失败不能拖垮业务：打印到 stderr 后继续用 JUL 默认配置
            System.err.println("[AppLogger] 初始化 logging.properties 失败：" + e);
        }
    }

    public static Logger getLogger(Class<?> clazz) {
        init();
        return Logger.getLogger(clazz.getName());
    }

    public static Logger getLogger(String name) {
        init();
        return Logger.getLogger(name);
    }

    public static void info(String loggerName, String message) {
        getLogger(loggerName).info(message);
    }

    public static void warn(String loggerName, String message) {
        getLogger(loggerName).warning(message);
    }

    public static void error(String loggerName, String message, Throwable t) {
        getLogger(loggerName).log(Level.SEVERE, message, t);
    }

    /** 是否已按 logging.properties 完成初始化（测试/排查用）。 */
    public static boolean isInitialized() {
        return INITIALIZED.get();
    }
}
