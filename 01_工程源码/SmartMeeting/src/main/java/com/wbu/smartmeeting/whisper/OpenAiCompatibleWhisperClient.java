package com.wbu.smartmeeting.whisper;

import com.fasterxml.jackson.databind.JsonNode;
import com.wbu.smartmeeting.model.TranscribeResult;
import com.wbu.smartmeeting.model.TranscriptionSegment;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.JsonUtil;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * OpenAI Audio Transcriptions 风格客户端（JDK HttpClient + multipart）。
 *
 * <p>请求：{@code POST {baseUrl}/v1/audio/transcriptions}，{@code Authorization: Bearer {apiKey}}，
 * multipart 字段 {@code file / model / language / response_format=verbose_json}。
 * 连接超时 5s、整请求超时 {@code whisper.timeoutSeconds}（默认 600s）；失败重试 1 次（间隔 2s），
 * 仍失败抛 {@code BusinessException(TRANSCRIBE_FAILED)} / {@code WHISPER_UNAVAILABLE}，
 * message 按 01 §3.5 归类：连接被拒 / 超时 / 空文本 / HTTP 非 200。</p>
 *
 * <p>切云端零改动：{@code whisper.provider=openai} + {@code baseUrl=https://api.openai.com/v1} + {@code apiKey=sk-...} + {@code model=whisper-1}。</p>
 */
public class OpenAiCompatibleWhisperClient implements WhisperClient {

    private static final Logger LOG = AppLogger.getLogger("whisper");

    /** 最大尝试次数：1 次正常 + 1 次重试。 */
    private static final int MAX_ATTEMPTS = 2;
    private static final long RETRY_INTERVAL_MS = 2000L;

    public static final String MSG_CONNECT = "无法连接转写服务，请确认本地 Whisper 服务已启动";
    public static final String MSG_TIMEOUT = "转写超时，请稍后重试";
    public static final String MSG_EMPTY_TEXT = "未识别到有效语音内容";
    public static final String MSG_AUDIO_UNUSABLE = "录制文件不可用，无法转写";

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;
    private final HttpClient http;

    public OpenAiCompatibleWhisperClient(String baseUrl, String apiKey, String model, int timeoutSeconds) {
        this.baseUrl = normalize(baseUrl == null || baseUrl.isBlank() ? "http://127.0.0.1:8790" : baseUrl);
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null || model.isBlank() ? "whisper-1" : model;
        this.timeoutSeconds = timeoutSeconds <= 0 ? 600 : timeoutSeconds;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    private static String normalize(String url) {
        String s = url.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    /** 转写端点：{@code {baseUrl}/v1/audio/transcriptions}（baseUrl 已带 /v1 时不重复）。 */
    public String transcribeEndpoint() {
        if (baseUrl.endsWith("/v1/audio/transcriptions")) {
            return baseUrl;
        }
        if (baseUrl.endsWith("/v1")) {
            return baseUrl + "/audio/transcriptions";
        }
        return baseUrl + "/v1/audio/transcriptions";
    }

    /** 健康检查端点：{@code {root}/health}。 */
    public String healthEndpoint() {
        String root = baseUrl.endsWith("/v1") ? baseUrl.substring(0, baseUrl.length() - 3) : baseUrl;
        return root + "/health";
    }

    @Override
    public String model() {
        return model;
    }

    /**
     * {@code /health} 探测：仅当 HTTP 200 <b>且</b> {@code loaded==true} 才算健康
     * （与 {@link WhisperProcessManager#health()} 同一判据——本地服务载模型期间返回 200 + loaded=false，不算就绪）。
     * 任何异常（超时/连接失败/解析失败）都返回 false，不抛异常。
     */
    @Override
    public boolean health() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(healthEndpoint()))
                    .timeout(Duration.ofSeconds(1))
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                return false;
            }
            String body = resp.body() == null ? "" : resp.body().replace(" ", "");
            if (body.contains("\"loaded\"")) {
                return body.contains("\"loaded\":true");
            }
            // 响应里没有 loaded 字段（通用 HTTP 健康端点）：按 200 即健康处理
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public TranscribeResult transcribe(Path audioFile, String language) {
        if (audioFile == null || !Files.isRegularFile(audioFile)) {
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, MSG_AUDIO_UNUSABLE);
        }
        byte[] audio;
        try {
            audio = Files.readAllBytes(audioFile);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "读取待转写音频失败：" + audioFile + " -> " + e.getMessage());
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, MSG_AUDIO_UNUSABLE, e);
        }
        if (audio.length == 0) {
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, MSG_AUDIO_UNUSABLE);
        }
        String lang = (language == null || language.isBlank()) ? "zh" : language.trim();
        long startMs = System.currentTimeMillis();

        MultipartBodyBuilder body = new MultipartBodyBuilder()
                .addFile("file", audioFile.getFileName().toString(), "audio/wav", audio)
                .addField("model", model)
                .addField("language", lang)
                .addField("response_format", "verbose_json");
        byte[] payload = body.build();

        BusinessException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(transcribeEndpoint()))
                        .timeout(Duration.ofSeconds(timeoutSeconds))
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", body.contentType())
                        .header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                        .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int code = resp.statusCode();
                if (code != 200) {
                    BusinessException ex = new BusinessException(ErrorCode.TRANSCRIBE_FAILED,
                            "转写服务返回异常（HTTP " + code + "）");
                    if (code < 500) {
                        // 4xx 属于请求本身有误，重试无意义
                        throw ex;
                    }
                    last = ex;
                } else {
                    return parseResponse(resp.body(), startMs);
                }
            } catch (HttpTimeoutException e) {
                LOG.log(Level.WARNING, "转写请求超时（第 " + attempt + " 次）：" + timeoutSeconds + "s");
                last = new BusinessException(ErrorCode.TRANSCRIBE_FAILED, MSG_TIMEOUT, e);
            } catch (IOException e) {
                boolean refused = e instanceof ConnectException
                        || e.getCause() instanceof ConnectException
                        || (e.getMessage() != null && e.getMessage().toLowerCase().contains("refused"));
                LOG.log(Level.WARNING, "转写请求 IO 异常（第 " + attempt + " 次）：" + e);
                last = refused
                        ? new BusinessException(ErrorCode.WHISPER_UNAVAILABLE, MSG_CONNECT, e)
                        : new BusinessException(ErrorCode.TRANSCRIBE_FAILED, "转写服务连接异常，请稍后重试", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, "转写被中断，请稍后重试", e);
            }

            if (attempt < MAX_ATTEMPTS) {
                sleepQuietly(RETRY_INTERVAL_MS);
            }
        }
        throw last == null ? new BusinessException(ErrorCode.TRANSCRIBE_FAILED, "转写失败，请稍后重试") : last;
    }

    /**
     * 解析响应：{@code {"text":"...","segments":[{"start":0.0,"end":1.2,"text":"..."}]}}（秒 -> 毫秒）。
     */
    private TranscribeResult parseResponse(String body, long startMs) {
        JsonNode root;
        try {
            root = JsonUtil.mapper().readTree(body == null ? "" : body);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, "转写服务返回异常（响应解析失败）", e);
        }
        if (root == null || !root.isObject()) {
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, "转写服务返回异常（响应解析失败）");
        }
        String text = root.path("text").asText("").trim();
        if (text.isEmpty()) {
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, MSG_EMPTY_TEXT);
        }
        // 本地服务对静音/低信噪比录音会给出 suspicious=true（模型幻觉复读），此时不得当成有效纪要
        if (root.path("suspicious").asBoolean(false)) {
            String warning = root.path("warning").asText("");
            LOG.warning("转写结果被标记为疑似静音/低信噪比（suspicious=true），拒绝生成纪要：" + warning);
            throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, MSG_EMPTY_TEXT);
        }
        List<TranscriptionSegment> segments = new ArrayList<>();
        JsonNode segNode = root.path("segments");
        if (segNode.isArray()) {
            for (JsonNode n : segNode) {
                String segText = n.path("text").asText("").trim();
                if (segText.isEmpty()) {
                    continue;
                }
                long start = Math.round(n.path("start").asDouble(0.0) * 1000.0);
                long end = Math.round(n.path("end").asDouble(0.0) * 1000.0);
                segments.add(new TranscriptionSegment(start, end, segText));
            }
        }
        String usedModel = root.path("model").asText("");
        if (usedModel.isBlank()) {
            usedModel = model;
        }
        long elapsed = Math.max(0L, System.currentTimeMillis() - startMs);
        return new TranscribeResult(text, elapsed, usedModel, segments);
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
