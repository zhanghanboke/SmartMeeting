package com.wbu.smartmeeting.media.protocol;

/** UDP 包头里的媒体类型（1 字节）。 */
public enum MediaType {

    /** 注册包：空负载，仅用于让服务端记录本成员的 UDP 源地址。 */
    REGISTER(0x00),
    SCREEN(0x01),
    CAMERA(0x02),
    AUDIO_PCM(0x03);

    private final byte code;

    MediaType(int code) {
        this.code = (byte) code;
    }

    public byte code() {
        return code;
    }

    public static MediaType of(byte code) {
        for (MediaType t : values()) {
            if (t.code == code) {
                return t;
            }
        }
        return null;
    }
}
