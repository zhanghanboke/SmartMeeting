package com.wbu.smartmeeting.whisper;

import com.wbu.smartmeeting.model.TranscribeResult;

import java.nio.file.Path;

/**
 * 语音转写客户端抽象（多态：本地 faster-whisper 服务 / 云端 OpenAI 兼容接口 / Mock）。
 *
 * <p>实现：{@link OpenAiCompatibleWhisperClient}（HTTP）、{@link MockWhisperClient}（固定文本）。
 * 由 {@link WhisperClientFactory} 按 {@code whisper.provider} 创建。</p>
 */
public interface WhisperClient {

    /**
     * 转写一个 16k/单声道/16bit 的 wav 文件。
     *
     * @param audioFile 音频文件（本地路径）
     * @param language  语言代码（如 {@code zh}；为空用服务端/配置默认）
     * @return 转写结果（文本 + 耗时 + 模型 + 分段）
     * @throws com.wbu.smartmeeting.util.BusinessException 连接失败（WHISPER_UNAVAILABLE）或转写失败（TRANSCRIBE_FAILED），
     *         message 已按 01 §3.5 归类为可直接展示的中文
     */
    TranscribeResult transcribe(Path audioFile, String language);

    /** 服务健康探测（1s 超时，不抛异常）。 */
    boolean health();

    /** 配置的模型名（如 {@code small}）。 */
    String model();
}
