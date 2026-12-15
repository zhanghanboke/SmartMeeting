package com.wbu.smartmeeting.media.record;

/** 录制收尾结果（stopAndWait 返回）。relativePath 是相对 storage.root 的路径，写入 DB 用。 */
public record RecordingResult(boolean ok, String relativePath, String absolutePath, long bytes, long elapsedMs,
                              String message) {
}
