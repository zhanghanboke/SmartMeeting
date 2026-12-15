package com.wbu.smartmeeting.media;

import com.wbu.smartmeeting.media.capture.JpegFrameParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 从 mjpeg stdout 里按 SOI/EOI 切帧。 */
class JpegFrameParserTest {

    private static final byte[] F1 = {(byte) 0xFF, (byte) 0xD8, 0x11, 0x22, (byte) 0xFF, 0x00, 0x33, (byte) 0x9A, (byte) 0xFF, (byte) 0xD9};
    private static final byte[] F2 = {(byte) 0xFF, (byte) 0xD8, 0x44, 0x55, 0x66, (byte) 0xFF, (byte) 0xD9};

    @Test
    void 任意切分布局都能切出两帧() {
        byte[] stream = concat(F1, F2);
        JpegFrameParser p = new JpegFrameParser();
        List<byte[]> out = new ArrayList<>();
        int[] chunks = {1, 2, 3, 5, 7, 100};
        int pos = 0;
        int i = 0;
        while (pos < stream.length) {
            int n = Math.min(chunks[i % chunks.length], stream.length - pos);
            out.addAll(p.feed(Arrays.copyOfRange(stream, pos, pos + n), n));
            pos += n;
            i++;
        }
        assertEquals(2, out.size());
        assertArrayEquals(F1, out.get(0), "含 FF00 填充的帧应逐字节一致");
        assertArrayEquals(F2, out.get(1));
        assertFalse(p.inFrame());
    }

    @Test
    void 跳过前导垃圾与连续FFFF() {
        byte[] junk = concat(new byte[]{0x00, 0x12, (byte) 0xFF, 0x00},
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xFF, 0x10, (byte) 0xFF, (byte) 0xD9});
        List<byte[]> out = new JpegFrameParser().feed(junk, junk.length);
        assertEquals(1, out.size());
        assertEquals((byte) 0xFF, out.get(0)[0]);
        assertEquals((byte) 0xD8, out.get(0)[1], "从 SOI 起帧，前导垃圾不入帧");
    }

    @Test
    void 半帧状态与复位() {
        JpegFrameParser p = new JpegFrameParser();
        assertTrue(p.feed(new byte[]{(byte) 0xFF, (byte) 0xD8, 0x01}, 3).isEmpty());
        assertTrue(p.inFrame());
        p.reset();
        assertFalse(p.inFrame());
        assertTrue(p.feed(new byte[]{(byte) 0xFF, (byte) 0xD9}, 2).isEmpty(), "复位后孤立的 EOI 不产生帧");
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
