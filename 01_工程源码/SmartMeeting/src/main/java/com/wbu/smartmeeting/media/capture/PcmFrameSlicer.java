package com.wbu.smartmeeting.media.capture;

import java.util.ArrayList;
import java.util.List;

/**
 * 把 FFmpeg 麦克风的 s16le stdout 字节流切成固定大小的 PCM 帧。
 *
 * <p>16kHz / 16bit / 单声道 → 20ms = 320 采样 = 640 字节，与 UDP 包（fragTotal=1）和
 * AudioPlayer 的 20ms 时钟一致。余量留到下次 feed。</p>
 */
public final class PcmFrameSlicer {

    public static final int SAMPLE_RATE = 16000;
    public static final int BYTES_PER_FRAME = 640; // 20ms * 16000Hz * 2B

    private final byte[] acc = new byte[BYTES_PER_FRAME];
    private int filled;

    /** 喂入一段 stdout 数据，返回本次切出的完整 640B 帧（可能为空）。 */
    public List<byte[]> feed(byte[] buf, int len) {
        List<byte[]> frames = new ArrayList<>(4);
        if (buf == null) {
            return frames;
        }
        int n = Math.min(len, buf.length);
        int pos = 0;
        while (pos < n) {
            int copy = Math.min(BYTES_PER_FRAME - filled, n - pos);
            System.arraycopy(buf, pos, acc, filled, copy);
            filled += copy;
            pos += copy;
            if (filled == BYTES_PER_FRAME) {
                frames.add(acc.clone());
                filled = 0;
            }
        }
        return frames;
    }

    public void reset() {
        filled = 0;
    }
}
