package com.wbu.smartmeeting.media.capture;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 从 FFmpeg 的 mjpeg stdout 字节流里按 SOI(FFD8)/EOI(FFD9) 切出一帧帧完整 JPEG。
 *
 * <p>增量状态机：一次 feed 可以喂任意长度的字节（可能含 0 帧、1 帧或多帧），返回值是本次切出的全部完整帧。
 * 处理了 JPEG 熵编码里的 FF00 填充（视为数据）与连续 FFFF 填充字节。非线程安全，只在采集读线程里调用。</p>
 */
public final class JpegFrameParser {

    private static final int MAX_FRAME_BYTES = 4 * 1024 * 1024;
    private static final int SOI = 0xD8;
    private static final int EOI = 0xD9;

    private final ByteArrayOutputStream current = new ByteArrayOutputStream(64 * 1024);
    private boolean inFrame;
    private int prev = -1;

    /**
     * 喂入一段 stdout 数据，返回本次切出的完整 JPEG 帧列表（可能为空）。
     */
    public List<byte[]> feed(byte[] buf, int len) {
        List<byte[]> frames = new ArrayList<>(2);
        if (buf == null) {
            return frames;
        }
        int n = Math.min(len, buf.length);
        for (int i = 0; i < n; i++) {
            int b = buf[i] & 0xFF;
            if (!inFrame) {
                if (prev == 0xFF && b == SOI) {
                    current.reset();
                    current.write(0xFF);
                    current.write(SOI);
                    inFrame = true;
                    prev = -1;
                } else {
                    prev = b;
                }
                continue;
            }
            current.write(b);
            if (prev == 0xFF && b == EOI) {
                frames.add(current.toByteArray());
                current.reset();
                inFrame = false;
                prev = -1;
            } else if (prev == 0xFF && b != 0xFF) {
                // 非 EOI 的标记（如 FF C4 / FF DB）或 FF00 填充：正常数据
                prev = -1;
            } else {
                prev = b; // b==0xFF 时保留，用于下个字节再判 FFD9
            }
            if (current.size() > MAX_FRAME_BYTES) {
                // 脏数据，丢掉重来，避免 OOM
                current.reset();
                inFrame = false;
                prev = -1;
            }
        }
        return frames;
    }

    /** 当前是否处于"已看到 SOI、还没看到 EOI"的半帧状态。 */
    public boolean inFrame() {
        return inFrame;
    }

    /** 丢帧时清理半帧状态（例如采集进程重启）。 */
    public void reset() {
        current.reset();
        inFrame = false;
        prev = -1;
    }
}
