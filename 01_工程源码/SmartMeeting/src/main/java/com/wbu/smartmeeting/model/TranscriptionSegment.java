package com.wbu.smartmeeting.model;

/**
 * Whisper 转写分段（时间单位毫秒；OpenAI verbose_json 的 start/end 为秒，解析时 ×1000）。
 *
 * @param startMs 起始毫秒（用于生成 [hh:mm:ss] 时间戳行）
 * @param endMs   结束毫秒
 * @param text    该段文本
 */
public record TranscriptionSegment(long startMs, long endMs, String text) {

    public TranscriptionSegment {
        text = text == null ? "" : text.trim();
    }
}
