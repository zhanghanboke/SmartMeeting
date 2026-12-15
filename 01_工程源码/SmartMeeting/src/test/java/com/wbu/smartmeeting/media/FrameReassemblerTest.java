package com.wbu.smartmeeting.media;

import com.wbu.smartmeeting.media.client.FrameReassembler;
import com.wbu.smartmeeting.media.protocol.MediaType;
import com.wbu.smartmeeting.media.protocol.PacketCodec;
import com.wbu.smartmeeting.media.protocol.PacketHeader;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UDP 乱序/丢片下的重组。 */
class FrameReassemblerTest {

    @Test
    void 乱序收齐后还原原始帧() {
        byte[] payload = new byte[4000];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) (i * 7);
        }
        List<byte[]> frags = PacketCodec.encodeFragments(
                new PacketHeader(MediaType.SCREEN.code(), 1, 2, 10, 0, 1, 5L), payload);
        assertEquals(4, frags.size());
        List<Integer> order = new ArrayList<>(Arrays.asList(0, 1, 2, 3));
        Collections.shuffle(order);

        FrameReassembler r = new FrameReassembler();
        byte[] got = null;
        for (int idx : order) {
            PacketCodec.DecodedPacket d = PacketCodec.decode(frags.get(idx), frags.get(idx).length);
            got = r.accept(d.header(), d.payload());
        }
        assertArrayEquals(payload, got);
        assertEquals(0, r.pendingCount(), "收齐后应释放缓冲");
    }

    @Test
    void 丢片返回null且sweep清理残片() throws Exception {
        byte[] payload = new byte[4000];
        List<byte[]> frags = PacketCodec.encodeFragments(
                new PacketHeader(MediaType.SCREEN.code(), 1, 2, 10, 0, 1, 5L), payload);
        FrameReassembler r = new FrameReassembler();
        PacketCodec.DecodedPacket d0 = PacketCodec.decode(frags.get(0), frags.get(0).length);
        assertNull(r.accept(d0.header(), d0.payload()));
        assertEquals(1, r.pendingCount());
        Thread.sleep(600);
        assertEquals(1, r.sweep(System.currentTimeMillis()));
        assertEquals(0, r.pendingCount());
    }

    @Test
    void 单片帧直接返回() {
        byte[] pcm = new byte[640];
        Arrays.fill(pcm, (byte) 3);
        PacketHeader h = new PacketHeader(MediaType.AUDIO_PCM.code(), 1, 2, 3, 0, 1, 5L);
        assertArrayEquals(pcm, new FrameReassembler().accept(h, pcm));
    }

    @Test
    void 非法片号被丢弃() {
        FrameReassembler r = new FrameReassembler();
        PacketHeader bad = new PacketHeader(MediaType.SCREEN.code(), 1, 2, 10, 7, 4, 5L);
        assertNull(r.accept(bad, new byte[10]));
        assertTrue(r.pendingCount() == 0);
    }
}
