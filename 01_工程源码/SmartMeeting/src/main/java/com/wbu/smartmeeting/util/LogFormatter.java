package com.wbu.smartmeeting.util;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.Formatter;
import java.util.logging.LogRecord;

/**
 * 日志格式器（02_系统架构设计.md §10）：
 * {@code MM-dd HH:mm:ss.SSS LEVEL [thread] Class - msg}，异常附完整堆栈。
 */
public final class LogFormatter extends Formatter {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS");

    @Override
    public String format(LogRecord record) {
        String time = LocalDateTime.ofInstant(Instant.ofEpochMilli(record.getMillis()), ZoneId.systemDefault()).format(TS);
        String loggerName = record.getLoggerName() == null ? "-" : shortClassName(record.getLoggerName());
        String thread = Thread.currentThread().getName();
        StringBuilder sb = new StringBuilder(160);
        sb.append(time).append(' ')
          .append(record.getLevel().getName()).append(" [").append(thread).append("] ")
          .append(loggerName).append(" - ")
          .append(formatMessage(record))
          .append(System.lineSeparator());
        Throwable thrown = record.getThrown();
        if (thrown != null) {
            StringWriter sw = new StringWriter();
            thrown.printStackTrace(new PrintWriter(sw));
            sb.append(sw);
        }
        return sb.toString();
    }

    /** {@code com.wbu.smartmeeting.service.impl.FooServiceImpl} -> {@code FooServiceImpl}。 */
    static String shortClassName(String fullName) {
        int idx = fullName.lastIndexOf('.');
        return idx < 0 ? fullName : fullName.substring(idx + 1);
    }
}
