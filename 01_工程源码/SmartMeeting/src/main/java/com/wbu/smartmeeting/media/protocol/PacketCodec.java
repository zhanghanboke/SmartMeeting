package com.wbu.smartmeeting.media.protocol;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * 28 字节包头编解码 + 1200 字节分片。纯函数、无 IO，可单测。
 *
 * <pre>
 * 偏移  字段        字节
 * 0     magic       2   0x53 0x4D ("SM")
 * 2     version     1   0x01
 * 3     mediaType   1   MediaType.code()
 * 4     roomId      4   服务端下发
 * 8     senderId    2   房间内 memberId
 * 10    frameSeq    4   该路媒体帧号
 * 14    fragSeq     2   第几片
 * 16    fragTotal   2   总片数
 * 18    reserved    2   保留，恒为 0（解码时跳过，保证 ts 落在 20..27）
 * 20    ts          8   毫秒
 * 28    payload     <=1200
 * </pre>
 */
public final class PacketCodec {

    public static final int HEADER_SIZE = 28;
    public static final int MAX_PAYLOAD = 1200;
    public static final int MAX_DATAGRAM = HEADER_SIZE + MAX_PAYLOAD;
    /** 保护阈值：单帧最大 4MB（1280x720 JPEG 约 0.1MB，留足余量防脏数据撑爆内存）。 */
    public static final int MAX_FRAME_BYTES = 4 * 1024 * 1024;

    private static final byte MAGIC_0 = (byte) 0x53;
    private static final byte MAGIC_1 = (byte) 0x4D;
    private static final byte VERSION = 0x01;

    private PacketCodec() {
    }

    /** 解码结果：包头 + 本片负载（拷贝出来的独立数组，长度 0 表示无负载）。 */
    public record DecodedPacket(PacketHeader header, byte[] payload) {
    }

    /**
     * 把一帧数据切成若干 UDP 数据报（每片自带完整包头）。
     * payload 为空时也产出 1 片（用于 REGISTER 注册包）。
     */
    public static List<byte[]> encodeFragments(PacketHeader proto, byte[] payload) {
        int len = payload == null ? 0 : payload.length;
        int total = len == 0 ? 1 : (len + MAX_PAYLOAD - 1) / MAX_PAYLOAD;
        if (total > 0xFFFF) {
            throw new IllegalArgumentException("单帧过大，分片数超 65535");
        }
        List<byte[]> out = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            int off = i * MAX_PAYLOAD;
            int n = Math.max(0, Math.min(MAX_PAYLOAD, len - off));
            byte[] datagram = new byte[HEADER_SIZE + n];
            ByteBuffer b = ByteBuffer.wrap(datagram).order(ByteOrder.BIG_ENDIAN);
            b.put(MAGIC_0).put(MAGIC_1).put(VERSION).put(proto.mediaType());
            b.putInt(proto.roomId());
            b.putShort((short) proto.senderId());
            b.putInt(proto.frameSeq());
            b.putShort((short) i);
            b.putShort((short) total);
            b.putShort((short) 0); // 保留 2 字节（对齐 28B 头部：ts 落在 [20..27]，payload 从 28 开始）
            b.putLong(proto.ts());
            if (n > 0) {
                b.put(payload, off, n);
            }
            out.add(datagram);
        }
        return out;
    }

    /** 一帧不分片的快捷方法（音频 640B 走这里）。 */
    public static byte[] encodeSingle(PacketHeader header, byte[] payload) {
        return encodeFragments(header, payload).get(0);
    }

    /** REGISTER 注册包：空负载、frameSeq=0、fragTotal=1。 */
    public static byte[] registerPacket(int roomId, int senderId, long ts) {
        return encodeSingle(new PacketHeader(MediaType.REGISTER.code(), roomId, senderId, 0, 0, 1, ts), new byte[0]);
    }

    /**
     * 解码一个数据报；magic/version/长度 不合法返回 null（调用方直接丢弃）。
     */
    public static DecodedPacket decode(byte[] buf, int len) {
        if (buf == null || len < HEADER_SIZE || len > buf.length) {
            return null;
        }
        ByteBuffer b = ByteBuffer.wrap(buf, 0, len).order(ByteOrder.BIG_ENDIAN);
        byte m0 = b.get();
        byte m1 = b.get();
        byte ver = b.get();
        if (m0 != MAGIC_0 || m1 != MAGIC_1 || ver != VERSION) {
            return null;
        }
        byte mediaType = b.get();
        int roomId = b.getInt();
        int senderId = b.getShort() & 0xFFFF;
        int frameSeq = b.getInt();
        int fragSeq = b.getShort() & 0xFFFF;
        int fragTotal = b.getShort() & 0xFFFF;
        b.getShort(); // 跳过保留字段（offset 18..19），使 ts 从 offset 20 读起
        long ts = b.getLong();
        int payloadLen = len - HEADER_SIZE;
        byte[] payload = new byte[payloadLen];
        if (payloadLen > 0) {
            b.get(payload, 0, payloadLen);
        }
        return new DecodedPacket(new PacketHeader(mediaType, roomId, senderId, frameSeq, fragSeq, fragTotal, ts), payload);
    }
}
