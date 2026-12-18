package com.wbu.smartmeeting.media.client;

import com.wbu.smartmeeting.media.protocol.PacketCodec;
import com.wbu.smartmeeting.media.protocol.PacketHeader;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 分片重组：按 (roomId, senderId, mediaType, frameSeq) 收齐一片帧的所有分片再交付。
 *
 * <p>不做重传：MJPEG 帧间无依赖，丢一帧只是闪一下；音频丢 20ms 不可闻。
 * 残片清理：收到更新帧 / 超过 500ms（{@link #sweep(long)}，由客户端定时线程调用）。</p>
 */
public final class FrameReassembler {

    public static final long STALE_MS = 500;
    /**
     * 并发活跃半帧上限：超过 {@code MAX_BUFFERED_FRAMES} 先 sweep 清超时半帧；
     * 达到硬上限 {@code HARD_LIMIT_FRAMES = 2×} 后不再为"新帧号"新建缓冲（已在收的半帧不受影响），
     * 防畸形分片海量 frameSeq 造成内存尖峰。
     */
    public static final int MAX_BUFFERED_FRAMES = 64;
    /** 硬上限（= 2 × MAX_BUFFERED_FRAMES）：达到后新帧号的分片直接丢弃。 */
    public static final int HARD_LIMIT_FRAMES = MAX_BUFFERED_FRAMES * 2;
    /** fragTotal 的合理上限（1200B * 4096 ≈ 4.9MB，超过必是脏数据）。 */
    private static final int MAX_FRAGMENTS = 4096;

    private record FrameKey(int roomId, int senderId, int mediaType, int frameSeq) {
    }

    private static final class Buffer {
        final byte[][] frags;
        final long createdMs;
        int received;

        Buffer(int total, long now) {
            this.frags = new byte[total][];
            this.createdMs = now;
        }
    }

    private final ConcurrentHashMap<FrameKey, Buffer> buffers = new ConcurrentHashMap<>();

    /**
     * 收一片。返回一帧的完整字节（齐了）或 null（还没齐 / 数据非法）。
     * 单片的帧（fragTotal==1，如音频）直接原样返回。
     */
    public byte[] accept(PacketHeader h, byte[] payload) {
        if (h.fragTotal() <= 1) {
            return payload == null ? new byte[0] : payload;
        }
        if (h.fragTotal() > MAX_FRAGMENTS || h.fragSeq() >= h.fragTotal()) {
            return null;
        }
        FrameKey key = new FrameKey(h.roomId(), h.senderId(), (int) h.mediaType(), h.frameSeq());
        if (buffers.size() >= MAX_BUFFERED_FRAMES) {
            sweep(System.currentTimeMillis());
            // 硬上限：已到 2× 且该帧此前没开缓冲 → 直接丢（已存在的半帧仍可继续收齐）
            if (!buffers.containsKey(key) && buffers.size() >= HARD_LIMIT_FRAMES) {
                return null;
            }
        }
        Buffer buf = buffers.computeIfAbsent(key, k -> new Buffer(h.fragTotal(), System.currentTimeMillis()));
        if (buf.frags.length != h.fragTotal()) {
            buffers.remove(key);
            return null;
        }
        synchronized (buf) {
            if (buf.frags[h.fragSeq()] == null) {
                buf.frags[h.fragSeq()] = payload == null ? new byte[0] : payload;
                buf.received++;
            }
            if (buf.received == buf.frags.length) {
                buffers.remove(key);
                int total = 0;
                for (byte[] f : buf.frags) {
                    total += f == null ? 0 : f.length;
                }
                if (total > PacketCodec.MAX_FRAME_BYTES) {
                    return null;
                }
                byte[] out = new byte[total];
                int off = 0;
                for (byte[] f : buf.frags) {
                    if (f != null) {
                        System.arraycopy(f, 0, out, off, f.length);
                        off += f.length;
                    }
                }
                return out;
            }
        }
        return null;
    }

    /** 清掉超时的半帧，返回清理数量。 */
    public int sweep(long nowMs) {
        int removed = 0;
        for (Map.Entry<FrameKey, Buffer> e : buffers.entrySet()) {
            if (nowMs - e.getValue().createdMs > STALE_MS) {
                if (buffers.remove(e.getKey(), e.getValue())) {
                    removed++;
                }
            }
        }
        return removed;
    }

    public int pendingCount() {
        return buffers.size();
    }

    public void clear() {
        buffers.clear();
    }
}
