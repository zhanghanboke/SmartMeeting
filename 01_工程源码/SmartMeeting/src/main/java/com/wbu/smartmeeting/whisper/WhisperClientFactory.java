package com.wbu.smartmeeting.whisper;

import com.wbu.smartmeeting.util.Config;

/**
 * 转写客户端工厂：按 {@code whisper.provider} 选实现（{@code local} / {@code openai} 共用
 * {@link OpenAiCompatibleWhisperClient}，{@code mock} 用 {@link MockWhisperClient}）。
 *
 * <p>默认从 {@link Config} 读配置；也提供显式参数重载便于测试/切换云端。</p>
 */
public final class WhisperClientFactory {

    /** 从配置创建（{@code whisper.provider/baseUrl/apiKey/model/timeoutSeconds}）。 */
    public static WhisperClient create() {
        String provider = Config.get("whisper.provider", "local").trim().toLowerCase();
        if ("mock".equals(provider)) {
            return new MockWhisperClient(Config.get("whisper.model", "mock"));
        }
        return new OpenAiCompatibleWhisperClient(
                Config.get("whisper.baseUrl", "http://127.0.0.1:8790"),
                Config.get("whisper.apiKey", "local"),
                Config.get("whisper.model", "small"),
                Config.getInt("whisper.timeoutSeconds", 600));
    }

    /** 显式参数创建（provider=mock 时忽略 baseUrl/apiKey）。 */
    public static WhisperClient create(String provider, String baseUrl, String apiKey, String model, int timeoutSeconds) {
        if (provider != null && "mock".equalsIgnoreCase(provider.trim())) {
            return new MockWhisperClient(model);
        }
        return new OpenAiCompatibleWhisperClient(baseUrl, apiKey, model, timeoutSeconds);
    }
}
