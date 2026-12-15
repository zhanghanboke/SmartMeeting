package com.wbu.smartmeeting.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RollingFileHandler 单元测试：文件名固定、UTF-8、超限滚动、保留个数上限、写入即可读。
 */
class RollingFileHandlerTest {

    @Test
    @DisplayName("日志写到固定文件名 logs 下的 smartmeeting.log（UTF-8 中文可读）")
    void writesToExactFileName(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("smartmeeting.log");
        RollingFileHandler handler = new RollingFileHandler(file, 1024 * 1024, 3, StandardCharsets.UTF_8);
        Logger logger = Logger.getLogger("RollingFileHandlerTest.writes");
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.INFO);
        logger.addHandler(handler);
        try {
            logger.info("测试中文日志：注册成功 memberName=demo01");
            handler.flush();
            assertTrue(Files.isRegularFile(file), "应生成指定文件名的日志文件");
            String content = Files.readString(file, StandardCharsets.UTF_8);
            assertTrue(content.contains("测试中文日志：注册成功 memberName=demo01"), content);
            assertTrue(content.contains("INFO ["), "应含级别与线程名：" + content);
            assertTrue(content.contains("] writes - 测试中文日志"), "应含 logger 短名与分隔符：" + content);
            assertTrue(content.contains(" - "), content);
            assertFalse(Files.exists(dir.resolve("smartmeeting.log.0")), "不应产生 JUL 风格的 .0 文件");
        } finally {
            logger.removeHandler(handler);
            handler.close();
        }
    }

    @Test
    @DisplayName("超过 limit 时滚动为 .1 / .2，最多保留 count 个文件（最旧丢弃）")
    void rotatesAndKeepsMaxFiles(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("smartmeeting.log");
        // 每条约 100 字节，limit=400 字节 -> 约 4 条滚一次
        RollingFileHandler handler = new RollingFileHandler(file, 400, 3, StandardCharsets.UTF_8);
        Logger logger = Logger.getLogger("RollingFileHandlerTest.rotate");
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.INFO);
        logger.addHandler(handler);
        try {
            for (int i = 0; i < 40; i++) {
                logger.info("第 " + i + " 条日志：用于触发滚动，" + "x".repeat(60));
            }
            handler.flush();
            assertTrue(Files.isRegularFile(file), "当前日志文件应存在");
            assertTrue(Files.isRegularFile(dir.resolve("smartmeeting.log.1")), "应滚动出 .1 备份");
            assertTrue(Files.isRegularFile(dir.resolve("smartmeeting.log.2")), "应滚动出 .2 备份");
            assertFalse(Files.exists(dir.resolve("smartmeeting.log.3")), "超过 count=3 不再保留更旧备份");
            assertTrue(Files.size(file) <= 400, "当前文件不应超过 limit：" + Files.size(file));

            // 最旧的备份被丢弃：.2 里不应出现第 0 条，当前文件里应是较新的日志
            String newest = Files.readString(file, StandardCharsets.UTF_8);
            assertTrue(newest.contains("第 39 条日志"), "最新一条应在当前文件：" + newest);
            assertFalse(newest.contains("第 0 条日志"), "最早的日志应已滚出当前文件");
        } finally {
            logger.removeHandler(handler);
            handler.close();
        }
    }

    @Test
    @DisplayName("追加写：文件已存在时接着写，不覆盖历史")
    void appendMode(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("smartmeeting.log");
        Files.writeString(file, "历史日志行\n", StandardCharsets.UTF_8);
        RollingFileHandler handler = new RollingFileHandler(file, 1024 * 1024, 3, StandardCharsets.UTF_8);
        Logger logger = Logger.getLogger("RollingFileHandlerTest.append");
        logger.setUseParentHandlers(false);
        logger.addHandler(handler);
        try {
            logger.info("新日志行");
            handler.flush();
            String content = Files.readString(file, StandardCharsets.UTF_8);
            assertTrue(content.startsWith("历史日志行"), "历史内容应保留");
            assertTrue(content.contains("新日志行"));
        } finally {
            logger.removeHandler(handler);
            handler.close();
        }
    }

    @Test
    @DisplayName("LogFormatter：格式为 MM-dd HH:mm:ss.SSS LEVEL [thread] Class - msg，异常带堆栈")
    void formatterLayout() {
        LogFormatter formatter = new LogFormatter();
        java.util.logging.LogRecord record = new java.util.logging.LogRecord(Level.WARNING, "测试消息");
        record.setLoggerName("com.wbu.smartmeeting.service.impl.FooServiceImpl");
        record.setMillis(0L);
        String line = formatter.format(record);
        assertTrue(line.matches("^\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3} WARNING \\[[^\\]]+\\] FooServiceImpl - 测试消息\\R$"),
                "日志格式不符：" + line);
        assertEquals("FooServiceImpl", LogFormatter.shortClassName("com.wbu.smartmeeting.service.impl.FooServiceImpl"));
        assertEquals("Bare", LogFormatter.shortClassName("Bare"));

        java.util.logging.LogRecord withError = new java.util.logging.LogRecord(Level.SEVERE, "出错了");
        withError.setThrown(new IllegalStateException("模拟异常"));
        String errLine = formatter.format(withError);
        assertTrue(errLine.contains("IllegalStateException: 模拟异常"), errLine);
        assertTrue(errLine.contains("\tat "), "应包含堆栈行");
    }
}
