package com.wbu.smartmeeting.media;

import com.wbu.smartmeeting.media.capture.PcmFrameSlicer;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** s16le 字节流 → 640B（20ms）PCM 帧。 */
class PcmFrameSlicerTest {

    @Test
    void 按640字节切帧且余量留到下次() {
        PcmFrameSlicer s = new PcmFrameSlicer();
        byte[] b = new byte[1000];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) i;
        }
        List<byte[]> out = s.feed(b, b.length);
        assertEquals(1, out.size());
        assertEquals(640, out.get(0).length);

        byte[] rest = new byte[200];
        Arrays.fill(rest, (byte) 9);
        assertTrue(s.feed(rest, rest.length).isEmpty(), "360 + 200 = 560 还不到帧");

        byte[] tail = new byte[80];
        Arrays.fill(tail, (byte) 9);
        List<byte[]> out2 = s.feed(tail, tail.length);
        assertEquals(1, out2.size());
        assertEquals(640, out2.get(0).length);
        assertEquals((byte) 9, out2.get(0)[639], "末尾字节来自 tail");
    }

    @Test
    void 一次喂多帧() {
        PcmFrameSlicer s = new PcmFrameSlicer();
        byte[] b = new byte[640 * 3 + 100];
        List<byte[]> out = s.feed(b, b.length);
        assertEquals(3, out.size());
        assertTrue(s.feed(new byte[0], 0).isEmpty());
    }
}
