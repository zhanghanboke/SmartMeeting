package com.wbu.smartmeeting.media.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wbu.smartmeeting.media.protocol.MediaType;
import com.wbu.smartmeeting.media.protocol.MessageType;
import com.wbu.smartmeeting.media.protocol.PacketCodec;
import com.wbu.smartmeeting.media.protocol.PacketHeader;
import com.wbu.smartmeeting.media.protocol.SignalMessage;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * 会议媒体服务（内嵌，单例）：TCP 9527 信令 + UDP 9528 媒体单播转发。
 *
 * <p>无数据库依赖，只维护内存态房间；可随任意客户端进程内启动（{@code MediaServerBootstrap}），
 * 也可用 {@code MediaServerMain} 独立启动。协议见 02 架构文档 §5.2 / §5.3。</p>
 *
 * <p>线程：accept 线程（每连接一条读线程）、UDP 收发线程（单线程，收一片转一片）、清扫线程（每 2s，
 * 15s 无心跳判离线）。</p>
 */
public final class MeetingMediaServer {

    private static final Logger LOG = Logger.getLogger("media.server");
    private static final long IDLE_TIMEOUT_MS = 15_000;
    private static final long END_ROOM_CLOSE_DELAY_SEC = 5;
    private static final MeetingMediaServer INSTANCE = new MeetingMediaServer();

    public static MeetingMediaServer getInstance() {
        return INSTANCE;
    }

    private final RoomRegistry registry = new RoomRegistry();
    private volatile ServerSocket serverSocket;
    private volatile DatagramSocket udpSocket;
    private volatile boolean running;
    private volatile int tcpPort;
    private volatile int udpPort;
    private Thread acceptThread;
    private Thread udpThread;
    private ScheduledExecutorService sut;
    private final byte[] udpIn = new byte[PacketCodec.MAX_DATAGRAM + 64];
    private final byte[] udpOut = new byte[PacketCodec.MAX_DATAGRAM + 64];

    private MeetingMediaServer() {
    }

    /**
     * 启动服务（幂等）。端口被占用时抛 {@link java.net.BindException}（由 MediaServerBootstrap 捕获后降级为客户端）。
     */
    public synchronized void start(int tcpPort, int udpPort) throws IOException {
        if (running) {
            return;
        }
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(tcpPort));
        DatagramSocket ds;
        try {
            ds = new DatagramSocket(new InetSocketAddress(udpPort));
            ds.setReceiveBufferSize(1024 * 1024);
        } catch (IOException e) {
            ss.close();
            throw e;
        }
        this.serverSocket = ss;
        this.udpSocket = ds;
        this.tcpPort = tcpPort;
        this.udpPort = udpPort;
        this.running = true;

        acceptThread = new Thread(this::acceptLoop, "media-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        udpThread = new Thread(this::udpLoop, "media-udp");
        udpThread.setDaemon(true);
        udpThread.start();
        sut = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "media-sweeper");
            t.setDaemon(true);
            return t;
        });
        sut.scheduleWithFixedDelay(this::sweepSafely, 2, 2, TimeUnit.SECONDS);
        LOG.info(() -> "会议媒体服务已启动：TCP " + tcpPort + " / UDP " + udpPort);
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        for (Room room : registry.all()) {
            closeRoom(room);
        }
        registry.clear();
        ServerSocket ss = serverSocket;
        serverSocket = null;
        if (ss != null) {
            try {
                ss.close();
            } catch (IOException ignored) {
                // 关就关了
            }
        }
        DatagramSocket ds = udpSocket;
        udpSocket = null;
        if (ds != null) {
            ds.close();
        }
        if (sut != null) {
            sut.shutdownNow();
            sut = null;
        }
        LOG.info("会议媒体服务已停止");
    }

    public boolean isRunning() {
        return running;
    }

    public int getTcpPort() {
        return tcpPort;
    }

    public int getUdpPort() {
        return udpPort;
    }

    public RoomRegistry registry() {
        return registry;
    }

    // ------------------------------------------------------------------ TCP 信令

    private void acceptLoop() {
        ServerSocket ss = serverSocket;
        while (running && ss != null) {
            try {
                Socket s = ss.accept();
                s.setTcpNoDelay(true);
                new ClientConnection(s, this).start();
            } catch (IOException e) {
                if (running) {
                    LOG.warning(() -> "accept 失败：" + e.getMessage());
                }
            }
        }
    }

    /** 处理一条客户端信令（由各连接读线程调用）。 */
    public void onMessage(ClientConnection conn, SignalMessage msg) {
        conn.touch();
        try {
            switch (msg.type()) {
                case AUTH -> handleAuth(conn, msg);
                case HEARTBEAT -> handleHeartbeat(conn, msg);
                case CREATE -> handleCreate(conn, msg);
                case JOIN -> handleJoin(conn, msg);
                case LEAVE -> handleLeave(conn, msg);
                case START -> handleStart(conn, msg);
                case END -> handleEnd(conn, msg);
                case MEMBER_LIST -> handleMemberList(conn, msg);
                case MEDIA_STATE -> handleMediaState(conn, msg);
                default -> error(conn, msg.seq(), "INVALID_PARAM", "不支持的消息类型：" + msg.type());
            }
        } catch (RuntimeException e) {
            LOG.warning(() -> "处理 " + msg.type() + " 异常：" + e);
            error(conn, msg.seq(), "INTERNAL_ERROR", "服务端处理失败：" + e.getMessage());
        }
    }

    /** 连接断开：把成员从房间摘掉并广播。 */
    public void onDisconnect(ClientConnection conn) {
        LOG.info(() -> "连接断开 session=" + conn.getSessionId().substring(0, 8));
        leaveCurrentRoom(conn, "DISCONNECT");
    }

    private void handleAuth(ClientConnection conn, SignalMessage msg) {
        long userId = msg.num("userId", -1);
        String name = msg.str("memberName", "");
        if (userId <= 0 || name.isEmpty()) {
            error(conn, msg.seq(), "INVALID_PARAM", "AUTH 需要 userId 与 memberName");
            return;
        }
        conn.setUserId(userId);
        conn.setMemberName(name);
        conn.setAuthed(true);
        ObjectNode d = SignalMessage.node();
        d.put("sessionId", conn.getSessionId());
        d.put("userId", userId);
        conn.send(SignalMessage.of(MessageType.AUTH_OK, msg.seq(), d));
        LOG.fine(() -> "AUTH 成功 userId=" + userId + " name=" + name);
    }

    private void handleHeartbeat(ClientConnection conn, SignalMessage msg) {
        ObjectNode d = SignalMessage.node();
        d.put("ts", msg.ts());
        d.put("serverTime", System.currentTimeMillis());
        conn.send(SignalMessage.of(MessageType.HEARTBEAT_ACK, msg.seq(), d));
    }

    private void handleCreate(ClientConnection conn, SignalMessage msg) {
        if (!conn.isAuthed()) {
            error(conn, msg.seq(), "NOT_AUTHENTICATED", "请先 AUTH");
            return;
        }
        String meetingNo = msg.str("meetingNo", "");
        if (meetingNo.isEmpty()) {
            error(conn, msg.seq(), "INVALID_PARAM", "meetingNo 不能为空");
            return;
        }
        leaveCurrentRoom(conn, "LEAVE");
        Room room = registry.getOrCreate(meetingNo, conn.getUserId());
        room.setHostUserId(conn.getUserId());
        boolean isNew = room.memberByUser(conn.getUserId()) == null;
        RoomMember member = room.addMember(conn.getUserId(), conn.getMemberName(), true);
        member.setConnection(conn);
        conn.setRoom(room);
        conn.setMember(member);
        conn.send(SignalMessage.of(MessageType.CREATE_OK, msg.seq(), room.roomJson(member.getMemberId())));
        if (isNew) {
            broadcast(room, MessageType.MEMBER_JOINED, joinedJson(member), conn);
        }
        LOG.info(() -> "CREATE room " + meetingNo + " roomId=" + room.getRoomId() + " host=" + conn.getMemberName());
    }

    private void handleJoin(ClientConnection conn, SignalMessage msg) {
        if (!conn.isAuthed()) {
            error(conn, msg.seq(), "NOT_AUTHENTICATED", "请先 AUTH");
            return;
        }
        String meetingNo = msg.str("meetingNo", "");
        if (meetingNo.isEmpty()) {
            error(conn, msg.seq(), "INVALID_PARAM", "meetingNo 不能为空");
            return;
        }
        leaveCurrentRoom(conn, "LEAVE");
        Room room = registry.getOrCreate(meetingNo, 0L);
        boolean isNew = room.memberByUser(conn.getUserId()) == null;
        RoomMember member = room.addMember(conn.getUserId(), conn.getMemberName(), false);
        member.setConnection(conn);
        conn.setRoom(room);
        conn.setMember(member);
        conn.send(SignalMessage.of(MessageType.JOIN_OK, msg.seq(), room.roomJson(member.getMemberId())));
        if (isNew) {
            broadcast(room, MessageType.MEMBER_JOINED, joinedJson(member), conn);
        }
        LOG.info(() -> "JOIN room " + meetingNo + " member=" + conn.getMemberName() + " memberId=" + member.getMemberId());
    }

    private void handleLeave(ClientConnection conn, SignalMessage msg) {
        leaveCurrentRoom(conn, "LEAVE");
        ObjectNode d = SignalMessage.node();
        conn.send(SignalMessage.of(MessageType.LEAVE_OK, msg.seq(), d));
    }

    private void handleStart(ClientConnection conn, SignalMessage msg) {
        Room room = conn.getRoom();
        RoomMember member = conn.getMember();
        if (room == null || member == null) {
            error(conn, msg.seq(), "MEETING_NOT_FOUND", "尚未加入会议");
            return;
        }
        if (!member.isHost()) {
            error(conn, msg.seq(), "FORBIDDEN", "仅会议主持人可执行该操作");
            return;
        }
        if (!"SCHEDULED".equals(room.getStatus())) {
            error(conn, msg.seq(), "MEETING_STATE_INVALID", "当前状态不允许开始会议：" + room.getStatus());
            return;
        }
        room.setStatus("ONGOING");
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", room.getMeetingNo());
        d.put("startedAt", System.currentTimeMillis());
        conn.send(SignalMessage.of(MessageType.MEETING_STARTED, msg.seq(), d));
        broadcast(room, MessageType.MEETING_STARTED, d, conn);
        LOG.info(() -> "会议开始 " + room.getMeetingNo());
    }

    private void handleEnd(ClientConnection conn, SignalMessage msg) {
        Room room = conn.getRoom();
        RoomMember member = conn.getMember();
        if (room == null || member == null) {
            error(conn, msg.seq(), "MEETING_NOT_FOUND", "尚未加入会议");
            return;
        }
        if (!member.isHost()) {
            error(conn, msg.seq(), "FORBIDDEN", "仅会议主持人可执行该操作");
            return;
        }
        if (!"ONGOING".equals(room.getStatus())) {
            error(conn, msg.seq(), "MEETING_STATE_INVALID", "当前状态不允许结束会议：" + room.getStatus());
            return;
        }
        room.setStatus("ENDED");
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", room.getMeetingNo());
        d.put("endedAt", System.currentTimeMillis());
        d.put("reason", "HOST_END");
        conn.send(SignalMessage.of(MessageType.MEETING_ENDED, msg.seq(), d));
        broadcast(room, MessageType.MEETING_ENDED, d, conn);
        LOG.info(() -> "会议结束 " + room.getMeetingNo() + "，5s 后关闭房间连接");
        ScheduledExecutorService s = this.sut;
        if (s != null) {
            try {
                s.schedule(() -> closeRoom(room), END_ROOM_CLOSE_DELAY_SEC, TimeUnit.SECONDS);
            } catch (RuntimeException ignored) {
                // 服务正在停止
            }
        }
    }

    private void handleMemberList(ClientConnection conn, SignalMessage msg) {
        Room room = conn.getRoom();
        if (room == null) {
            error(conn, msg.seq(), "MEETING_NOT_FOUND", "尚未加入会议");
            return;
        }
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", room.getMeetingNo());
        d.set("members", room.membersJson());
        conn.send(SignalMessage.of(MessageType.MEMBER_LIST_OK, msg.seq(), d));
    }

    private void handleMediaState(ClientConnection conn, SignalMessage msg) {
        Room room = conn.getRoom();
        RoomMember member = conn.getMember();
        if (room == null || member == null) {
            error(conn, msg.seq(), "MEETING_NOT_FOUND", "尚未加入会议");
            return;
        }
        boolean screen = msg.bool("screen", false);
        boolean camera = msg.bool("camera", false);
        boolean mic = msg.bool("mic", false);
        member.setMedia(screen, camera, mic);
        ObjectNode d = SignalMessage.node();
        d.put("memberId", member.getMemberId());
        d.put("screen", screen);
        d.put("camera", camera);
        d.put("mic", mic);
        conn.send(SignalMessage.of(MessageType.MEMBER_MEDIA_STATE, msg.seq(), d));
        broadcast(room, MessageType.MEMBER_MEDIA_STATE, d, conn);
    }

    // ------------------------------------------------------------------ UDP 媒体

    private void udpLoop() {
        DatagramSocket ds = udpSocket;
        DatagramPacket in = new DatagramPacket(udpIn, udpIn.length);
        while (running && ds != null && !ds.isClosed()) {
            try {
                in.setLength(udpIn.length);
                ds.receive(in);
                forwardOne(ds, in.getLength(), in.getAddress(), in.getPort());
            } catch (IOException e) {
                if (running && ds != null && !ds.isClosed()) {
                    LOG.fine(() -> "UDP 接收异常：" + e.getMessage());
                }
            } catch (RuntimeException e) {
                LOG.warning(() -> "UDP 处理异常：" + e);
            }
        }
    }

    private void forwardOne(DatagramSocket ds, int len, java.net.InetAddress from, int fromPort) throws IOException {
        PacketCodec.DecodedPacket dp = PacketCodec.decode(udpIn, len);
        if (dp == null) {
            return;
        }
        PacketHeader h = dp.header();
        Room room = registry.byRoomId(h.roomId());
        if (room == null) {
            return;
        }
        RoomMember sender = room.member(h.senderId());
        if (sender == null) {
            return;
        }
        long now = System.currentTimeMillis();
        sender.touch(now);
        if (h.mediaType() == MediaType.REGISTER.code()) {
            // 学源地址：服务端只能从收到的 REGISTER 包知道往哪个 ip:port 回发
            sender.setUdpAddress(new InetSocketAddress(from, fromPort));
            return;
        }
        // 单播转发：注册过 UDP 地址的其他成员都转发（"谁在发"由发送方决定，接收方按需渲染；
        // 不再用接收方的 media 三开关过滤 —— 那三个开关语义是"我在发什么"，用它当订阅位会让不发流的参会者收不到任何画面）
        System.arraycopy(udpIn, 0, udpOut, 0, len);
        for (RoomMember m : room.snapshot()) {
            if (m.getMemberId() == h.senderId()) {
                continue;
            }
            InetSocketAddress addr = m.getUdpAddress();
            if (addr == null) {
                continue;
            }
            try {
                ds.send(new DatagramPacket(udpOut, len, addr));
            } catch (IOException e) {
                LOG.fine(() -> "转发失败 memberId=" + m.getMemberId() + "：" + e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ 广播 / 清理 / 小工具

    private void broadcast(Room room, MessageType type, ObjectNode data, ClientConnection exclude) {
        for (RoomMember m : room.snapshot()) {
            ClientConnection c = m.getConnection();
            if (c != null && c != exclude && !c.isClosed()) {
                c.send(SignalMessage.push(type, data));
            }
        }
    }

    private ObjectNode joinedJson(RoomMember member) {
        ObjectNode d = SignalMessage.node();
        d.set("member", member.toJson());
        return d;
    }

    private void error(ClientConnection conn, long seq, String code, String message) {
        ObjectNode d = SignalMessage.node();
        d.put("code", code);
        d.put("message", message);
        conn.send(SignalMessage.of(MessageType.ERROR, seq, d));
    }

    /** 把连接从当前房间摘掉并广播 MEMBER_LEFT。 */
    private void leaveCurrentRoom(ClientConnection conn, String reason) {
        Room room = conn.getRoom();
        RoomMember member = conn.getMember();
        conn.setRoom(null);
        conn.setMember(null);
        if (room == null || member == null) {
            return;
        }
        room.removeMember(member.getMemberId());
        ObjectNode d = SignalMessage.node();
        d.put("memberId", member.getMemberId());
        d.put("reason", reason);
        broadcast(room, MessageType.MEMBER_LEFT, d, conn);
        LOG.info(() -> "成员离开 " + room.getMeetingNo() + " memberId=" + member.getMemberId() + " reason=" + reason);
    }

    private void closeRoom(Room room) {
        for (RoomMember m : room.snapshot()) {
            ClientConnection c = m.getConnection();
            if (c != null) {
                c.setRoom(null);
                c.setMember(null);
                c.closeQuietly();
            }
        }
        registry.remove(room.getMeetingNo());
    }

    private void sweepSafely() {
        try {
            sweep();
        } catch (RuntimeException e) {
            LOG.warning(() -> "清扫异常：" + e);
        }
    }

    /** 15s 无任何 TCP 消息（含心跳）判离线；空房间直接回收。 */
    private void sweep() {
        long now = System.currentTimeMillis();
        for (Room room : registry.all()) {
            for (RoomMember m : room.snapshot()) {
                if (now - m.getLastSeenMs() > IDLE_TIMEOUT_MS) {
                    room.removeMember(m.getMemberId());
                    ObjectNode d = SignalMessage.node();
                    d.put("memberId", m.getMemberId());
                    d.put("reason", "TIMEOUT");
                    broadcast(room, MessageType.MEMBER_LEFT, d, null);
                    ClientConnection c = m.getConnection();
                    if (c != null) {
                        c.setRoom(null);
                        c.setMember(null);
                        c.closeQuietly();
                    }
                    LOG.info(() -> "成员心跳超时 " + room.getMeetingNo() + " memberId=" + m.getMemberId());
                }
            }
            if (room.memberCount() == 0) {
                registry.remove(room.getMeetingNo());
            }
        }
    }
}
