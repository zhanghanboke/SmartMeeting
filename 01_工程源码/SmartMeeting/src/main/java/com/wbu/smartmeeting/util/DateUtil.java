package com.wbu.smartmeeting.util;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 时间工具：统一「精确到秒」的 LocalDateTime 口径与展示格式（yyyy-MM-dd HH:mm:ss）。
 */
public final class DateUtil {

    /** 界面/纪要/文件统一时间格式。 */
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 订单号里的时间片段格式。 */
    public static final DateTimeFormatter COMPACT_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private DateUtil() {
    }

    /** 当前时间，截断到秒（与 DATETIME 精度对齐，避免毫秒误差导致断言/算式不一致）。 */
    public static LocalDateTime now() {
        return LocalDateTime.now().withNano(0);
    }

    /** 格式化为 yyyy-MM-dd HH:mm:ss；null 返回“（无）”。 */
    public static String format(LocalDateTime time) {
        return time == null ? "（无）" : DATE_TIME.format(time);
    }

    /** 格式化，null 返回空串（界面拼接用）。 */
    public static String formatOrEmpty(LocalDateTime time) {
        return time == null ? "" : DATE_TIME.format(time);
    }

    /** 解析 yyyy-MM-dd HH:mm:ss 或 ISO-8601（yyyy-MM-ddTHH:mm:ss）；空/非法抛 IllegalArgumentException。 */
    public static LocalDateTime parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("时间文本为空");
        }
        String s = text.trim();
        try {
            return LocalDateTime.parse(s, DATE_TIME);
        } catch (DateTimeParseException ignored) {
            // 继续尝试 ISO
        }
        try {
            return LocalDateTime.parse(s);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("无法解析时间：" + text);
        }
    }

    /** 解析，失败返回 null。 */
    public static LocalDateTime parseOrNull(String text) {
        try {
            return parse(text);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 秒数 -> HH:mm:ss（时长展示，如 00:35:10）。 */
    public static String formatDuration(long totalSeconds) {
        long s = Math.max(0, totalSeconds);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        return String.format("%02d:%02d:%02d", h, m, sec);
    }

    /** 毫秒 -> [hh:mm:ss]（纪要时间戳行，向下取整到秒）。 */
    public static String formatTimestamp(long millis) {
        long sec = Math.max(0, millis) / 1000;
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        return String.format("[%02d:%02d:%02d]", h, m, s);
    }

    public static Timestamp toTimestamp(LocalDateTime time) {
        return time == null ? null : Timestamp.valueOf(time);
    }

    public static LocalDateTime fromTimestamp(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    /** 毫秒时间戳 -> LocalDateTime（截断到秒）。 */
    public static LocalDateTime ofEpochMillis(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()).withNano(0);
    }
}
