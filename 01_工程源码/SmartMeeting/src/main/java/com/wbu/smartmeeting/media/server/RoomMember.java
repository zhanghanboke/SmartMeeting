package com.wbu.smartmeeting.media.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wbu.smartmeeting.media.protocol.MediaType;
import com.wbu.smartmeeting.media.protocol.SignalMessage;

import java.net.InetSocketAddress;

/** 房间里的一个成员（内存态，不落库）：memberId / userId / 名字 / 是否主持人 / 三开关 / TCP 连接 / UDP 地址。 */
public final class RoomMember {

    private final int memberId;
    private final long userId;
    private final String memberName;
    private volatile boolean host;
    private volatile boolean screen;
    private volatile boolean camera;
    private volatile boolean mic;
    private volatile ClientConnection connection;
    private volatile InetSocketAddress udpAddress;
    private volatile long lastSeenMs = System.currentTimeMillis();

    public RoomMember(int memberId, long userId, String memberName, boolean host) {
        this.memberId = memberId;
        this.userId = userId;
        this.memberName = memberName;
        this.host = host;
    }

    public int getMemberId() {
        return memberId;
    }

    public long getUserId() {
        return userId;
    }

    public String getMemberName() {
        return memberName;
    }

    public boolean isHost() {
        return host;
    }

    public void setHost(boolean host) {
        this.host = host;
    }

    public boolean isScreen() {
        return screen;
    }

    public boolean isCamera() {
        return camera;
    }

    public boolean isMic() {
        return mic;
    }

    public void setMedia(boolean screen, boolean camera, boolean mic) {
        this.screen = screen;
        this.camera = camera;
        this.mic = mic;
    }

    public ClientConnection getConnection() {
        return connection;
    }

    public void setConnection(ClientConnection connection) {
        this.connection = connection;
    }

    public InetSocketAddress getUdpAddress() {
        return udpAddress;
    }

    public void setUdpAddress(InetSocketAddress udpAddress) {
        this.udpAddress = udpAddress;
    }

    public long getLastSeenMs() {
        return lastSeenMs;
    }

    public void touch(long nowMs) {
        this.lastSeenMs = nowMs;
    }

    /** 是否订阅了某一路媒体（服务端按订阅关系单播转发，不订阅不转发）。 */
    public boolean wants(byte mediaType) {
        if (mediaType == MediaType.SCREEN.code()) {
            return screen;
        }
        if (mediaType == MediaType.CAMERA.code()) {
            return camera;
        }
        if (mediaType == MediaType.AUDIO_PCM.code()) {
            return mic;
        }
        return false;
    }

    public ObjectNode toJson() {
        ObjectNode n = SignalMessage.node();
        n.put("memberId", memberId);
        n.put("userId", userId);
        n.put("memberName", memberName);
        n.put("isHost", host);
        ObjectNode media = n.putObject("media");
        media.put("screen", screen);
        media.put("camera", camera);
        media.put("mic", mic);
        return n;
    }
}
