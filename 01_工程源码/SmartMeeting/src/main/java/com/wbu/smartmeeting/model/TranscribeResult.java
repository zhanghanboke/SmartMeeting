package com.wbu.smartmeeting.model;

/**
 * Whisper 转写结果（{@code TranscriptionSegment} + 文本 + 耗时 + 模型）。
 *
 * @param text      转写全文（非空）
 * @param elapsedMs 转写耗时（毫秒）
 * @param model     模型名，如 {@code small} / {@code whisper-1} / {@code mock}
 * @param segments  分段（含起止毫秒），可能为空表（服务端不支持 verbose_json 时）——此时不得编造时间戳
 */
public record TranscribeResult(String text, long elapsedMs, String model, java.util.List<TranscriptionSegment> segments) {

    public TranscribeResult {
        segments = segments == null ? java.util.List.of() : java.util.List.copyOf(segments);
    }

    /** 只要文本时的便捷构造（无分段）。 */
    public static TranscribeResult ofText(String text, long elapsedMs, String model) {
        return new TranscribeResult(text, elapsedMs, model, java.util.List.of());
    }

    public boolean hasSegments() {
        return segments != null && !segments.isEmpty();
    }
}
