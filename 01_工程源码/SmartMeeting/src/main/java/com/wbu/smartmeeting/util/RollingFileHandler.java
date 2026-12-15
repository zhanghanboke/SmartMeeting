package com.wbu.smartmeeting.util;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.SimpleFormatter;

/**
 * 滚动文件日志处理器：固定文件名 {@code logs/smartmeeting.log}，单文件超过 {@code limit}（默认 5MB）时滚动为
 * {@code smartmeeting.log.1}、{@code .2}…（默认保留 3 个文件，最旧的丢弃）。
 *
 * <p>为什么不用 {@code java.util.logging.FileHandler}：它在 {@code count>1} 时会把当前文件命名为
 * {@code xxx.log.0}（不带 .0 的 {@code smartmeeting.log} 反而不存在），与“日志文件就是 logs/smartmeeting.log”的约定不符。
 * 本类继承 {@link Handler} 自己控制滚动，文件名与数量都符合约定。</p>
 *
 * <p>配置（{@code logging.properties}，无参构造时由 JUL 反射创建并读取）：
 * <pre>
 * com.wbu.smartmeeting.util.RollingFileHandler.file=logs/smartmeeting.log
 * com.wbu.smartmeeting.util.RollingFileHandler.limit=5242880
 * com.wbu.smartmeeting.util.RollingFileHandler.count=3
 * com.wbu.smartmeeting.util.RollingFileHandler.encoding=UTF-8
 * </pre>
 */
public class RollingFileHandler extends Handler {

    /** 与 logging.properties 中处理器全限定名一致的前缀。 */
    private static final String PROP_PREFIX = RollingFileHandler.class.getName();

    private final Path file;
    private final long limitBytes;
    private final int maxFiles;
    private final Charset charset;

    private OutputStream out;
    private long written;

    /** JUL 反射用无参构造：读取 LogManager 里以本类全名开头的配置项。 */
    public RollingFileHandler() throws IOException {
        this(Paths.get(prop("file", "logs/smartmeeting.log")),
                parseLong(prop("limit", "5242880"), 5L * 1024 * 1024),
                (int) parseLong(prop("count", "3"), 3),
                charsetOf(prop("encoding", "UTF-8")));
    }

    /** 可注入构造（测试用）。 */
    RollingFileHandler(Path file, long limitBytes, int maxFiles, Charset charset) throws IOException {
        this.file = file.toAbsolutePath().normalize();
        this.limitBytes = Math.max(1L, limitBytes);
        this.maxFiles = Math.max(1, maxFiles);
        this.charset = charset == null ? StandardCharsets.UTF_8 : charset;
        Path parent = this.file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        this.written = Files.isRegularFile(this.file) ? Files.size(this.file) : 0L;
        this.out = new FileOutputStream(this.file.toFile(), true);
        setLevel(Level.INFO);
        setFormatter(new LogFormatter());
    }

    private static String prop(String key, String defaultValue) {
        String v = LogManager.getLogManager().getProperty(PROP_PREFIX + "." + key);
        return (v == null || v.isBlank()) ? defaultValue : v.trim();
    }

    private static long parseLong(String text, long defaultValue) {
        try {
            return Long.parseLong(text.trim());
        } catch (RuntimeException e) {
            return defaultValue;
        }
    }

    private static Charset charsetOf(String name) {
        try {
            return Charset.forName(name);
        } catch (RuntimeException e) {
            return StandardCharsets.UTF_8;
        }
    }

    @Override
    public synchronized void publish(LogRecord record) {
        if (record == null || !isLoggable(record)) {
            return;
        }
        String text;
        try {
            Formatter formatter = getFormatter();
            text = formatter == null ? new SimpleFormatter().format(record) : formatter.format(record);
        } catch (RuntimeException e) {
            return;
        }
        byte[] bytes = text.getBytes(charset);
        try {
            if (out == null) {
                reopen();
            }
            if (written + bytes.length > limitBytes && written > 0) {
                rotate();
            }
            out.write(bytes);
            out.flush();
            written += bytes.length;
        } catch (IOException e) {
            // 日志自身失败不能影响业务：写 stderr 后放弃这一条
            System.err.println("[RollingFileHandler] 写日志失败：" + e);
        }
    }

    /** 滚动：smartmeeting.log -> .1 -> .2 …（超出 maxFiles 的丢弃）。 */
    private void rotate() throws IOException {
        closeStream();
        int backups = Math.max(0, maxFiles - 1);
        if (backups == 0) {
            Files.deleteIfExists(file);
        } else {
            Path oldest = backup(backups);
            Files.deleteIfExists(oldest);
            for (int i = backups - 1; i >= 1; i--) {
                Path from = backup(i);
                if (Files.isRegularFile(from)) {
                    Files.move(from, backup(i + 1), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            if (Files.isRegularFile(file)) {
                Files.move(file, backup(1), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        out = new FileOutputStream(file.toFile(), false);
        written = 0L;
    }

    private Path backup(int index) {
        return file.resolveSibling(file.getFileName().toString() + "." + index);
    }

    private void reopen() throws IOException {
        out = new FileOutputStream(file.toFile(), true);
    }

    private void closeStream() {
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
                // 关闭失败无需处理
            } finally {
                out = null;
            }
        }
    }

    @Override
    public synchronized void flush() {
        if (out != null) {
            try {
                out.flush();
            } catch (IOException ignored) {
                // 忽略
            }
        }
    }

    @Override
    public synchronized void close() {
        closeStream();
    }

    /** 当前日志文件路径（测试/排查用）。 */
    Path file() {
        return file;
    }
}
