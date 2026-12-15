package com.wbu.smartmeeting.whisper;

import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.ErrorCode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;

/**
 * {@code multipart/form-data} 请求体构造器（给 Whisper HTTP 调用用；纯函数、可单测）。
 *
 * <p>产出形如：
 * <pre>
 * --{boundary}CRLF
 * Content-Disposition: form-data; name="file"; filename="meeting.wav"CRLF
 * Content-Type: audio/wavCRLF
 * CRLF
 * {文件字节}CRLF
 * --{boundary}CRLF
 * Content-Disposition: form-data; name="model"CRLF
 * CRLF
 * smallCRLF
 * --{boundary}--CRLF
 * </pre>
 */
public final class MultipartBodyBuilder {

    private static final byte[] CRLF = "\r\n".getBytes(StandardCharsets.ISO_8859_1);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String boundary;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
    private byte[] built;

    public MultipartBodyBuilder() {
        this("----SmartMeetingFormBoundary" + Long.toHexString(RANDOM.nextLong()));
    }

    /** 指定 boundary（测试用固定值，便于断言字节）。 */
    public MultipartBodyBuilder(String boundary) {
        if (boundary == null || boundary.isBlank()) {
            throw new IllegalArgumentException("boundary 不能为空");
        }
        this.boundary = boundary;
    }

    public String boundary() {
        return boundary;
    }

    /** 请求头 Content-Type 的值。 */
    public String contentType() {
        return "multipart/form-data; boundary=" + boundary;
    }

    /** 追加普通文本字段。 */
    public MultipartBodyBuilder addField(String name, String value) {
        writeAscii("--" + boundary + "\r\n");
        writeAscii("Content-Disposition: form-data; name=\"" + safeName(name) + "\"\r\n\r\n");
        writeUtf8(value == null ? "" : value);
        write(CRLF);
        built = null;
        return this;
    }

    /** 追加文件字段（字节数组）。 */
    public MultipartBodyBuilder addFile(String name, String filename, String contentType, byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        writeAscii("--" + boundary + "\r\n");
        writeAscii("Content-Disposition: form-data; name=\"" + safeName(name) + "\"; filename=\""
                + safeFilename(filename) + "\"\r\n");
        writeAscii("Content-Type: " + (contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType) + "\r\n\r\n");
        write(data);
        write(CRLF);
        built = null;
        return this;
    }

    /** 追加文件字段（从磁盘读）。 */
    public MultipartBodyBuilder addFile(String name, Path file, String contentType) {
        if (file == null) {
            throw new IllegalArgumentException("文件不能为空");
        }
        try {
            return addFile(name, file.getFileName().toString(), contentType, Files.readAllBytes(file));
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.IO_ERROR, "读取待上传音频失败：" + file.getFileName(), e);
        }
    }

    /** 结束并返回完整请求体字节（可重复调用，结果缓存）。 */
    public byte[] build() {
        if (built == null) {
            ByteArrayOutputStream copy = new ByteArrayOutputStream(out.size() + boundary.length() + 8);
            try {
                out.writeTo(copy);
            } catch (IOException ignored) {
                // ByteArrayOutputStream 不会抛
            }
            byte[] tail = ("--" + boundary + "--\r\n").getBytes(StandardCharsets.ISO_8859_1);
            copy.write(tail, 0, tail.length);
            built = copy.toByteArray();
        }
        return built.clone();
    }

    // ------------------------------------------------------------ 内部

    private void writeAscii(String text) {
        write(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private void writeUtf8(String text) {
        write(text.getBytes(StandardCharsets.UTF_8));
    }

    private void write(byte[] bytes) {
        try {
            out.write(bytes);
        } catch (IOException ignored) {
            // ByteArrayOutputStream 不会抛
        }
    }

    /** 去掉会破坏头部语法的字符。 */
    private static String safeName(String name) {
        return name == null ? "" : name.replace("\"", "").replace("\r", "").replace("\n", "");
    }

    private static String safeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "audio.wav";
        }
        return filename.replace("\"", "").replace("\r", "").replace("\n", "").replace("\\", "/");
    }
}
