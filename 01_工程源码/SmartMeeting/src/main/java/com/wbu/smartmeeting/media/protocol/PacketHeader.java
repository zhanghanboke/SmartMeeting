package com.wbu.smartmeeting.media.protocol;

/**
 * UDP 媒体包头（28 字节，大端）。字段布局见 02 架构文档 §5.3：
 * magic(2) version(1) mediaType(1) roomId(4) senderId(2) frameSeq(4) fragSeq(2) fragTotal(2) ts(8)。
 *
 * <p>magic / version 由 {@link PacketCodec} 校验，不进本对象。</p>
 */
public record PacketHeader(byte mediaType, int roomId, int senderId, int frameSeq, int fragSeq, int fragTotal, long ts) {
}
