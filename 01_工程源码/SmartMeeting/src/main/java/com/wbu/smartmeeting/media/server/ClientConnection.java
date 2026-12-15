package com.wbu.smartmeeting.media.server;

import com.wbu.smartmeeting.media.protocol.SignalMessage;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * 一条客户端 TCP 连接（一条线程读一行一条 JSON，交给 MeetingMediaServer 处理）。
 */
public final class ClientConnection implements Runnable {

    private static final Logger LOG = Logger.getLogger("media.server");

    private final Socket socket;
    private final MeetingMediaServer server;
    private final BufferedReader in;
    private final BufferedWriter out;
    private final String sessionId = UUID.randomUUID().toString();

    private volatile long userId = -1;
    private volatile String memberName = "";
    private volatile boolean authed;
    private volatile Room room;
    private volatile RoomMember member;
    private volatile boolean closed;

    public ClientConnection(Socket socket, MeetingMediaServer server) throws IOException {
        this.socket = socket;
        this.server = server;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
    }

    public void start() {
        Thread t = new Thread(this, "signaling-conn-" + sessionId.substring(0, 8));
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void run() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                SignalMessage msg = SignalMessage.fromJson(line);
                if (msg == null) {
                    LOG.warning(() -> "[" + sessionId.substring(0, 8) + "] 收到无法解析的信令行，已忽略");
                    continue;
                }
                server.onMessage(this, msg);
            }
        } catch (IOException e) {
            // 客户端断开
        } finally {
            closed = true;
            server.onDisconnect(this);
        }
    }

    /** 发一条信令（线程安全）。发送失败只关连接，不抛给调用方。 */
    public void send(SignalMessage msg) {
        if (closed) {
            return;
        }
        try {
            synchronized (this) {
                out.write(msg.toJson());
                out.write('\n');
                out.flush();
            }
        } catch (IOException e) {
            LOG.fine(() -> "向客户端发送 " + msg.type() + " 失败：" + e.getMessage());
            closeQuietly();
        }
    }

    public void closeQuietly() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
            // 关就关了
        }
    }

    public String getSessionId() {
        return sessionId;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public String getMemberName() {
        return memberName;
    }

    public void setMemberName(String memberName) {
        this.memberName = memberName == null ? "" : memberName;
    }

    public boolean isAuthed() {
        return authed;
    }

    public void setAuthed(boolean authed) {
        this.authed = authed;
    }

    public Room getRoom() {
        return room;
    }

    public void setRoom(Room room) {
        this.room = room;
    }

    public RoomMember getMember() {
        return member;
    }

    public void setMember(RoomMember member) {
        this.member = member;
    }

    public boolean isClosed() {
        return closed || socket.isClosed();
    }

    /** 收到任何 TCP 消息时刷新成员活跃时间（心跳判活用）。 */
    public void touch() {
        RoomMember m = this.member;
        if (m != null) {
            m.touch(System.currentTimeMillis());
        }
    }
}
