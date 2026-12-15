package com.wbu.smartmeeting.whisper;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.wbu.smartmeeting.model.TranscribeResult;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OpenAiCompatibleWhisperClient 单元测试：用 JDK 自带 HttpServer 起一个假的 OpenAI 兼容端点，
 * 验证 /health 判据（loaded=false 不算就绪）、multipart 请求、verbose_json 解析（秒→毫秒）、
 * 空文本/疑似静音/HTTP 非 200/超时重试 的失败文案（01 §3.5）。
 */
class OpenAiCompatibleWhisperClientTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger transcribeCalls = new AtomicInteger();
    private final AtomicReference<String> requestBody = new AtomicReference<>("");
    private final AtomicReference<String> contentType = new AtomicReference<>("");
    private final AtomicReference<String> authorization = new AtomicReference<>("");

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        server.start();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(String path, int status, String body) {
        server.createContext(path, (HttpExchange ex) -> {
            if (path.startsWith("/v1/audio")) {
                transcribeCalls.incrementAndGet();
                contentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
                authorization.set(ex.getRequestHeaders().getFirst("Authorization"));
                requestBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });
    }

    private Path tempWav(Path dir) throws IOException {
        Path wav = dir.resolve("meeting_482930175.wav");
        Files.write(wav, new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
        return wav;
    }

    @Test
    @DisplayName("health：200 且 loaded=false 不算就绪；loaded=true 才算（与本地服务契约一致）")
    void healthRequiresLoadedTrue() {
        handle("/health", 200, "{\"status\":\"ok\",\"model\":\"small\",\"loaded\":false}");
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl, "local", "small", 30);
        assertFalse(client.health(), "模型未载入时不应判为健康");

        server.removeContext("/health");
        handle("/health", 200, "{\"status\":\"ok\",\"model\":\"small\",\"device\":\"cpu\",\"loaded\":true}");
        assertTrue(client.health(), "loaded=true 才算健康");
        assertEquals(baseUrl + "/health", client.healthEndpoint());
        assertEquals(baseUrl + "/v1/audio/transcriptions", client.transcribeEndpoint());
    }

    @Test
    @DisplayName("transcribe：multipart 请求 + verbose_json 解析（segments 秒转毫秒）")
    void transcribeSuccess(@TempDir Path dir) throws IOException {
        handle("/v1/audio/transcriptions", 200, "{\"text\":\" 大家好，今天评审一下项目进度 \",\"model\":\"small\","
                + "\"segments\":[{\"id\":0,\"start\":0.0,\"end\":3.0,\"text\":\"大家好，\"},"
                + "{\"id\":1,\"start\":72.5,\"end\":90.0,\"text\":\"今天评审一下项目进度\"}]}");
        Path wav = tempWav(dir);
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl + "/", "local", "small", 30);

        TranscribeResult result = client.transcribe(wav, "zh");
        assertEquals("大家好，今天评审一下项目进度", result.text());
        assertEquals("small", result.model());
        assertTrue(result.elapsedMs() >= 0);
        assertEquals(2, result.segments().size());
        assertEquals(3000L, result.segments().get(0).endMs(), "秒应转成毫秒");
        assertEquals(72500L, result.segments().get(1).startMs());
        assertEquals("今天评审一下项目进度", result.segments().get(1).text());
        assertEquals(1, transcribeCalls.get(), "成功不应重试");

        // 请求侧：Bearer 鉴权 + multipart 头 + 字段齐全
        assertEquals("Bearer local", authorization.get());
        assertTrue(contentType.get().startsWith("multipart/form-data; boundary="), contentType.get());
        String body = requestBody.get();
        assertTrue(body.contains("name=\"file\"; filename=\"meeting_482930175.wav\""), body);
        assertTrue(body.contains("name=\"model\"\r\n\r\nsmall"), body);
        assertTrue(body.contains("name=\"language\"\r\n\r\nzh"), body);
        assertTrue(body.contains("name=\"response_format\"\r\n\r\nverbose_json"), body);
    }

    @Test
    @DisplayName("transcribe：空文本 -> 未识别到有效语音内容（不重试）")
    void emptyText(@TempDir Path dir) throws IOException {
        handle("/v1/audio/transcriptions", 200, "{\"text\":\"   \",\"segments\":[]}");
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl, "local", "small", 30);
        BusinessException e = assertThrows(BusinessException.class, () -> client.transcribe(tempWav(dir), "zh"));
        assertEquals(ErrorCode.TRANSCRIBE_FAILED, e.getErrorCode());
        assertEquals("未识别到有效语音内容", e.getMessage());
        assertEquals(1, transcribeCalls.get());
    }

    @Test
    @DisplayName("transcribe：suspicious=true（静音/低信噪比幻觉）不得产出纪要 -> 未识别到有效语音内容")
    void suspiciousRejected(@TempDir Path dir) throws IOException {
        handle("/v1/audio/transcriptions", 200, "{\"text\":\"謝謝謝謝謝謝\",\"suspicious\":true,"
                + "\"warning\":\"静音录音，疑似模型复读\",\"segments\":[]}");
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl, "local", "small", 30);
        BusinessException e = assertThrows(BusinessException.class, () -> client.transcribe(tempWav(dir), "zh"));
        assertEquals(ErrorCode.TRANSCRIBE_FAILED, e.getErrorCode());
        assertEquals("未识别到有效语音内容", e.getMessage());
    }

    @Test
    @DisplayName("transcribe：HTTP 400 不重试，文案为 转写服务返回异常（HTTP 400）")
    void http400NoRetry(@TempDir Path dir) throws IOException {
        handle("/v1/audio/transcriptions", 400, "{\"error\":{\"message\":\"file is required\",\"type\":\"invalid_request_error\"}}");
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl, "local", "small", 30);
        BusinessException e = assertThrows(BusinessException.class, () -> client.transcribe(tempWav(dir), "zh"));
        assertEquals(ErrorCode.TRANSCRIBE_FAILED, e.getErrorCode());
        assertEquals("转写服务返回异常（HTTP 400）", e.getMessage());
        assertEquals(1, transcribeCalls.get(), "4xx 不应重试");
    }

    @Test
    @DisplayName("transcribe：HTTP 503 重试 1 次后仍失败 -> 转写服务返回异常（HTTP 503）")
    void http503RetriesOnce(@TempDir Path dir) throws IOException {
        handle("/v1/audio/transcriptions", 503, "{\"error\":{\"message\":\"model not ready\"}}");
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl, "local", "small", 30);
        long start = System.currentTimeMillis();
        BusinessException e = assertThrows(BusinessException.class, () -> client.transcribe(tempWav(dir), "zh"));
        long elapsed = System.currentTimeMillis() - start;
        assertEquals("转写服务返回异常（HTTP 503）", e.getMessage());
        assertEquals(2, transcribeCalls.get(), "5xx 应重试 1 次（共 2 次请求）");
        assertTrue(elapsed >= 1900, "重试间隔应约 2s，实际 " + elapsed + "ms");
    }

    @Test
    @DisplayName("transcribe：音频文件不存在 -> 录制文件不可用，无法转写")
    void missingFile(@TempDir Path dir) {
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl, "local", "small", 30);
        BusinessException e = assertThrows(BusinessException.class,
                () -> client.transcribe(dir.resolve("not-exists.wav"), "zh"));
        assertEquals(ErrorCode.TRANSCRIBE_FAILED, e.getErrorCode());
        assertEquals("录制文件不可用，无法转写", e.getMessage());
        assertEquals(0, transcribeCalls.get());
    }

    @Test
    @DisplayName("transcribe：服务不可达 -> WHISPER_UNAVAILABLE「无法连接转写服务，请确认本地 Whisper 服务已启动」")
    void serviceUnreachable(@TempDir Path dir) throws IOException {
        // 立即停掉服务，构造端口拒绝连接
        server.stop(0);
        server = null;
        OpenAiCompatibleWhisperClient client = new OpenAiCompatibleWhisperClient(baseUrl, "local", "small", 2);
        BusinessException e = assertThrows(BusinessException.class, () -> client.transcribe(tempWav(dir), "zh"));
        assertEquals(ErrorCode.WHISPER_UNAVAILABLE, e.getErrorCode());
        assertEquals("无法连接转写服务，请确认本地 Whisper 服务已启动", e.getMessage());
    }
}
