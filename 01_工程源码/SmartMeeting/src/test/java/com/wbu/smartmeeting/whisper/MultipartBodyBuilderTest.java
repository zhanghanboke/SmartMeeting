package com.wbu.smartmeeting.whisper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MultipartBodyBuilder 单元测试：boundary / 头部 / 文件字节 / 结尾 CRLF。
 */
class MultipartBodyBuilderTest {

    private static final String BOUNDARY = "----TestBoundary123";

    @Test
    @DisplayName("contentType / boundary：头字段正确")
    void contentType() {
        MultipartBodyBuilder b = new MultipartBodyBuilder(BOUNDARY);
        assertEquals("multipart/form-data; boundary=----TestBoundary123", b.contentType());
        assertEquals(BOUNDARY, b.boundary());
    }

    @Test
    @DisplayName("addField + addFile：请求体结构正确（CRLF 分隔、结尾 --boundary--）")
    void bodyStructure() {
        byte[] fileBytes = "RIFF-fake-wav".getBytes(StandardCharsets.ISO_8859_1);
        MultipartBodyBuilder b = new MultipartBodyBuilder(BOUNDARY)
                .addFile("file", "meeting_482930175.wav", "audio/wav", fileBytes)
                .addField("model", "small")
                .addField("language", "zh")
                .addField("response_format", "verbose_json");
        String body = new String(b.build(), StandardCharsets.ISO_8859_1);

        assertTrue(body.startsWith("--" + BOUNDARY + "\r\n"), "应以 --boundary CRLF 开头");
        assertTrue(body.contains("Content-Disposition: form-data; name=\"file\"; filename=\"meeting_482930175.wav\"\r\n"));
        assertTrue(body.contains("Content-Type: audio/wav\r\n\r\n"));
        assertTrue(body.contains("RIFF-fake-wav\r\n"));
        assertTrue(body.contains("Content-Disposition: form-data; name=\"model\"\r\n\r\nsmall\r\n"));
        assertTrue(body.contains("Content-Disposition: form-data; name=\"language\"\r\n\r\nzh\r\n"));
        assertTrue(body.contains("Content-Disposition: form-data; name=\"response_format\"\r\n\r\nverbose_json\r\n"));
        assertTrue(body.endsWith("--" + BOUNDARY + "--\r\n"), "应以 --boundary-- CRLF 结尾");
        // 4 个 part（1 文件 + 3 字段）各有一次 Content-Disposition
        assertEquals(4, body.split("Content-Disposition: form-data", -1).length - 1);
        assertFalse(body.contains("\n\n"), "part 之间应以空行（CRLFCRLF）分隔头与体，不应出现裸 \\n\\n");
    }

    @Test
    @DisplayName("build：可重复调用且返回防御性拷贝；追加字段后缓存失效")
    void buildIsStableAndDefensive() {
        MultipartBodyBuilder b = new MultipartBodyBuilder(BOUNDARY).addField("model", "small");
        byte[] first = b.build();
        byte[] second = b.build();
        assertEquals(first.length, second.length);
        first[0] = 'X';
        assertEquals(second[0], b.build()[0], "build() 应返回拷贝，外部修改不影响内部缓存");

        int before = b.build().length;
        b.addField("language", "zh");
        assertTrue(b.build().length > before, "追加字段后应重建请求体");
    }

    @Test
    @DisplayName("中文值按 UTF-8 编码；文件名中的引号与换行被清理")
    void utf8AndSanitize() {
        byte[] body = new MultipartBodyBuilder(BOUNDARY)
                .addField("note", "会议纪要")
                .addFile("file", "a\"b\r\nc.wav", "audio/wav", new byte[]{1, 2, 3})
                .build();
        String text = new String(body, StandardCharsets.UTF_8);
        assertTrue(text.contains("会议纪要"));
        assertTrue(text.contains("filename=\"abc.wav\""), "引号与换行应被清理：" + text);
    }

    @Test
    @DisplayName("非法入参：空 boundary / 空文件内容")
    void invalidArgs() {
        assertThrows(IllegalArgumentException.class, () -> new MultipartBodyBuilder("  "));
        MultipartBodyBuilder b = new MultipartBodyBuilder(BOUNDARY);
        assertThrows(IllegalArgumentException.class, () -> b.addFile("file", "a.wav", "audio/wav", null));
        assertFalse(new String(b.build(), StandardCharsets.UTF_8).contains("Content-Disposition"));
    }
}
