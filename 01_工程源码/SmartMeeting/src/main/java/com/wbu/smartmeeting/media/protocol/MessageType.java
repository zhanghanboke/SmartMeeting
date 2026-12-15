package com.wbu.smartmeeting.media.protocol;

/** TCP 9527 信令消息类型（一行一条 JSON 信封里的 type 字段）。 */
public enum MessageType {

    AUTH, AUTH_OK,
    CREATE, CREATE_OK,
    JOIN, JOIN_OK,
    LEAVE, LEAVE_OK,
    MEMBER_JOINED, MEMBER_LEFT,
    START, END,
    MEETING_STARTED, MEETING_ENDED,
    MEMBER_LIST, MEMBER_LIST_OK,
    MEDIA_STATE, MEMBER_MEDIA_STATE,
    HEARTBEAT, HEARTBEAT_ACK,
    ERROR,
    /** 仅客户端本地合成，不过网。 */
    SIGNALING_ERROR;

    /** 宽松解析，未知类型返回 null（不抛异常，避免一条坏消息打死连接）。 */
    public static MessageType parse(String text) {
        if (text == null) {
            return null;
        }
        for (MessageType t : values()) {
            if (t.name().equals(text)) {
                return t;
            }
        }
        return null;
    }
}
