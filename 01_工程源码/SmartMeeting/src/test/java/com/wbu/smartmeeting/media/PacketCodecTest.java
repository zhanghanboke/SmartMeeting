package com.wbu.smartmeeting.media;

import com.wbu.smartmeeting.media.protocol.MediaType;
import com.wbu.smartmeeting.media.protocol.PacketCodec;
import com.wbu.smartmeeting.media.protocol.PacketHeader;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 28 字节包头 + 1200B 分片（纯逻辑，不依赖 ffmpeg/网络）。 */
class PacketCodecTest {

    @Test
    void 小负载单片往返一致() {
        PacketHeader h = new PacketHeader(MediaType.SCREEN.code(), 123456, 7, 42, 0, 1, 1767000000123L);
        byte[] payload = {1, 2, 3, 4, 5};
        List<byte[]> frags = PacketCodec.encodeFragments(h, payload);
        assertEquals(1, frags.size());
        byte[] dg = frags.get(0);
        assertEquals(PacketCodec.HEADER_SIZE + 5, dg.length);
        assertEquals(0x53, dg[0] & 0xFF);
        assertEquals(0x4D, dg[1] & 0xFF);
        assertEquals(0x01, dg[2] & 0xFF);
        assertEquals(MediaType.SCREEN.code(), dg[3]);

        PacketCodec.DecodedPacket dp = PacketCodec.decode(dg, dg.length);
        assertNotNull(dp);
        assertEquals(123456, dp.header().roomId());
        assertEquals(7, dp.header().senderId());
        assertEquals(42, dp.header().frameSeq());
        assertEquals(1, dp.header().fragTotal());
        assertEquals(0, dp.header().fragSeq());
        assertEquals(1767000000123L, dp.header().ts());
        assertArrayEquals(payload, dp.payload());
    }

    @Test
    void 大负载按1200字节分片() {
        byte[] big = new byte[5000];
        for (int i = 0; i < big.length; i++) {
            big[i] = (byte) (i * 31);
        }
        List<byte[]> frags = PacketCodec.encodeFragments(
                new PacketHeader(MediaType.CAMERA.code(), 9, 3, 1, 0, 1, 100L), big);
        assertEquals(5, frags.size(), "5000 = 1200*4 + 200");
        for (int i = 0; i < frags.size(); i++) {
            PacketCodec.DecodedPacket d = PacketCodec.decode(frags.get(i), frags.get(i).length);
            assertNotNull(d);
            assertEquals(i, d.header().fragSeq());
            assertEquals(5, d.header().fragTotal());
            assertTrue(frags.get(i).length <= PacketCodec.MAX_DATAGRAM);
        }
    }

    @Test
    void 注册包为空负载且仍是完整头() {
        byte[] reg = PacketCodec.registerPacket(9, 3, 100L);
        assertEquals(PacketCodec.HEADER_SIZE, reg.length);
        PacketCodec.DecodedPacket d = PacketCodec.decode(reg, reg.length);
        assertNotNull(d);
        assertEquals(MediaType.REGISTER.code(), d.header().mediaType());
        assertEquals(1, d.header().fragTotal());
        assertEquals(0, d.payload().length);
    }

    @Test
    void 头部偏移按文档28字节布局_保留2字节为0_ts在20_payload在28() {
        long ts = 1767000000123L;
        PacketHeader h = new PacketHeader(MediaType.SCREEN.code(), 0x01020304, 0x0A0B, 0x11223344, 0, 1, ts);
        byte[] payload = new byte[PacketCodec.MAX_PAYLOAD];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) (i * 13 + 7);
        }
        List<byte[]> frags = PacketCodec.encodeFragments(h, payload);
        assertEquals(1, frags.size());
        byte[] dg = frags.get(0);

        // 1200B 负载 → 数据报恰为 28 + 1200 = 1228 字节（头部 28，不再有尾部填充）
        assertEquals(28 + PacketCodec.MAX_PAYLOAD, dg.length);
        assertEquals(1228, dg.length);

        ByteBuffer b = ByteBuffer.wrap(dg).order(ByteOrder.BIG_ENDIAN);
        assertEquals((byte) 0x53, b.get(0));
        assertEquals((byte) 0x4D, b.get(1));
        assertEquals((byte) 0x01, b.get(2));
        assertEquals(MediaType.SCREEN.code(), b.get(3));

        // 逐字段读固定偏移：roomId@4 senderId@8 frameSeq@10 fragSeq@14 fragTotal@16 reserved@18 ts@20 payload@28
        assertEquals(0x01020304, b.getInt(4));
        assertEquals(0x0A0B, b.getShort(8) & 0xFFFF);
        assertEquals(0x11223344, b.getInt(10));
        assertEquals(0, b.getShort(14));
        assertEquals(1, b.getShort(16));
        assertEquals(0, b.getShort(18), "保留字段 offset 18..19 必须为 0");
        assertEquals(ts, b.getLong(20), "ts 从 offset 20 起 8 字节");

        byte[] at28 = Arrays.copyOfRange(dg, 28, dg.length);
        assertArrayEquals(payload, at28, "payload 从 offset 28 开始，无尾部多余字节");

        // 解码端同一口径
        PacketCodec.DecodedPacket dp = PacketCodec.decode(dg, dg.length);
        assertNotNull(dp);
        assertEquals(ts, dp.header().ts());
        assertArrayEquals(payload, dp.payload());
    }

    @Test
    void 非法数据报返回null不抛异常() {
        byte[] dg = PacketCodec.encodeSingle(
                new PacketHeader(MediaType.AUDIO_PCM.code(), 1, 2, 0, 0, 1, 1L), new byte[640]);
        byte[] badMagic = Arrays.copyOf(dg, dg.length);
        badMagic[0] = 0x00;
        assertNull(PacketCodec.decode(badMagic, badMagic.length));
        byte[] badVer = Arrays.copyOf(dg, dg.length);
        badVer[2] = 0x02;
        assertNull(PacketCodec.decode(badVer, badVer.length));
        assertNull(PacketCodec.decode(dg, 20), "长度不足 28");
    }
}
