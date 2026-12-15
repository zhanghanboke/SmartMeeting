package com.wbu.smartmeeting.media.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wbu.smartmeeting.media.MediaSettings;
import com.wbu.smartmeeting.media.MediaState;
import com.wbu.smartmeeting.media.audio.AudioPlayer;
import com.wbu.smartmeeting.media.capture.FrameSink;
import com.wbu.smartmeeting.media.protocol.MediaType;
import com.wbu.smartmeeting.media.protocol.MessageType;
import com.wbu.smartmeeting.media.protocol.PacketCodec;
import com.wbu.smartmeeting.media.protocol.PacketHeader;
import com.wbu.smartmeeting.media.protocol.SignalMessage;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * 会议媒体客户端门面：一条 TCP 信令 + 一个 UDP socket（收发同 socket）+ 播放器 + 重排器。
 *
 * <p>典型调用顺序（由 MeetingRoomController 驱动）：
 * <pre>
 *   MediaClient c = new MediaClient();
 *   c.addListener(uiListener);
 *   c.connect(host, tcpPort, udpPort);      // 连不上抛 MediaException(MEDIA_SERVER_UNAVAILABLE)
 *   c.authenticate(userId, memberName);      // AUTH → AUTH_OK
 *   c.createRoom(meetingNo, title);          // 主持人；或 c.joinRoom(meetingNo, userId, memberName)
 *   c.updateMediaState(new MediaState(true,true,true));   // 同时由 CaptureManager 启采集
 *   c.startMeeting(meetingNo); / c.endMeeting(meetingNo); // 仅主持人，服务端二次校验
 *   c.leave(); c.close();
 * </pre>
 * 回调都发生在后台线程（信令读线程 / UDP 收线程），UI 需自行切回 JavaFX 应用线程。</p>
 */
public final class MediaClient implements FrameSink, AutoCloseable {

    private static final Logger LOG = Logger.getLogger("media.client");
    private static final long CALL_TIMEOUT_MS = 3000;

    private final SignalingChannel channel = new SignalingChannel();
    private final CopyOnWriteArrayList<MediaListener> listeners = new CopyOnWriteArrayList<>();
    private final FrameReassembler reassembler = new FrameReassembler();
    private final Map<Integer, MemberView> members = new ConcurrentHashMap<>();
    private final MediaState localState = new MediaState();
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicInteger sweepTick = new AtomicInteger(0);

    private volatile String host = "127.0.0.1";
    private volatile int tcpPort = 9527;
    private volatile int udpPort = 9528;
    private volatile DatagramSocket udpSocket;
    private volatile UdpMediaSender sender;
    private volatile AudioPlayer audioPlayer;
    private volatile ScheduledExecutorService heartbeat;
    private volatile boolean connected;
    private volatile boolean authed;
    private volatile long userId = -1;
    private volatile String memberName = "";
    private volatile String meetingNo = "";
    private volatile int roomId;
    private volatile int memberId;
    private volatile String status = "SCHEDULED";
    /** 本地自预览开关（默认开）：发送端同时显示自己的屏幕/摄像头画面；仅本机生效，不改变网络转发。 */
    private volatile boolean localPreview = com.wbu.smartmeeting.util.Config.getBool("media.localPreview", true);

    // ------------------------------------------------------------------ 监听器

    public void addListener(MediaListener listener) {
        if (listener != null) {
            listeners.addIfAbsent(listener);
        }
    }

    public void removeListener(MediaListener listener) {
        listeners.remove(listener);
    }

    // ------------------------------------------------------------------ 状态查询

    public boolean isConnected() {
        return connected;
    }

    public String meetingNo() {
        return meetingNo;
    }

    public int roomId() {
        return roomId;
    }

    public int memberId() {
        return memberId;
    }

    public String status() {
        return status;
    }

    public MediaState localState() {
        return localState.copy();
    }

    public List<MemberView> members() {
        return new ArrayList<>(members.values());
    }

    public MemberView member(int id) {
        return members.get(id);
    }

    // ------------------------------------------------------------------ 连接 / 入会

    /** 连接服务端并打开 UDP 通道；失败抛 MediaException(MEDIA_SERVER_UNAVAILABLE / NETWORK_ERROR)。 */
    public void connect(String host, int tcpPort, int udpPort) {
        if (connected) {
            return;
        }
        this.host = host;
        this.tcpPort = tcpPort;
        this.udpPort = udpPort;
        channel.setOnMessage(this::handlePush);
        channel.setOnClosed(this::handleClosed);
        channel.connect(host, tcpPort, (int) CALL_TIMEOUT_MS);
        try {
            DatagramSocket ds = new DatagramSocket();
            ds.setReceiveBufferSize(512 * 1024);
            this.udpSocket = ds;
            this.sender = new UdpMediaSender(ds, new InetSocketAddress(host, udpPort));
            AudioPlayer ap = new AudioPlayer(MediaSettings.get().getBoolean("media.audio.playback", true));
            ap.start();
            this.audioPlayer = ap;
            Thread t = new Thread(() -> udpReceiveLoop(ds), "udp-media-receiver");
            t.setDaemon(true);
            t.start();
            this.closed.set(false);
            this.connected = true;
            LOG.info(() -> "MediaClient 已连接 " + host + ":" + tcpPort + "（UDP " + udpPort + "）");
        } catch (SocketException e) {
            channel.close();
            throw new MediaException("NETWORK_ERROR", "UDP socket 打开失败：" + e.getMessage(), e);
        }
    }

    /** AUTH：必须在 CREATE / JOIN 之前调用。返回 sessionId。 */
    public String authenticate(long userId, String memberName) {
        ObjectNode d = SignalMessage.node();
        d.put("userId", userId);
        d.put("memberName", memberName == null ? "" : memberName);
        SignalMessage resp = channel.call(MessageType.AUTH, d, CALL_TIMEOUT_MS);
        this.userId = userId;
        this.memberName = memberName == null ? "" : memberName;
        this.authed = true;
        return resp.str("sessionId", "");
    }

    /** 主持人建房（幂等；先 AUTH）。 */
    public JoinResult createRoom(String meetingNo, String title) {
        if (!authed) {
            throw new MediaException("NOT_AUTHENTICATED", "请先完成 AUTH 再建房");
        }
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", meetingNo);
        d.put("title", title == null ? "" : title);
        SignalMessage resp = channel.call(MessageType.CREATE, d, CALL_TIMEOUT_MS);
        return applyJoin(resp);
    }

    /** 参会者入会（若尚未 AUTH 会自动用入参完成 AUTH）。 */
    public JoinResult joinRoom(String meetingNo, long userId, String memberName) {
        if (!authed) {
            authenticate(userId, memberName);
        }
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", meetingNo);
        d.put("userId", userId);
        d.put("memberName", memberName == null ? "" : memberName);
        SignalMessage resp = channel.call(MessageType.JOIN, d, CALL_TIMEOUT_MS);
        return applyJoin(resp);
    }

    private JoinResult applyJoin(SignalMessage resp) {
        String no = resp.str("meetingNo", meetingNo);
        int rid = (int) resp.num("roomId", 0);
        int mid = (int) resp.num("memberId", 0);
        String st = resp.str("status", "SCHEDULED");
        long hostUser = resp.num("hostUserId", 0);
        List<MemberView> list = parseMembers(resp.raw("members"));
        this.meetingNo = no;
        this.roomId = rid;
        this.memberId = mid;
        this.status = st;
        members.clear();
        for (MemberView m : list) {
            members.put(m.memberId(), m);
        }
        UdpMediaSender s = this.sender;
        if (s != null) {
            s.setIds(rid, mid);
            s.sendRegister();
        }
        startHeartbeat();
        fireMembers();
        LOG.info(() -> "入会成功 meeting=" + no + " roomId=" + rid + " memberId=" + mid + " status=" + st);
        return new JoinResult(no, rid, mid, st, hostUser, list);
    }

    /** 主持人开始会议（服务端会二次校验 host/状态）。返回后本地状态置 ONGOING 并回调 onMeetingState。 */
    public void startMeeting(String meetingNo) {
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", meetingNo);
        channel.call(MessageType.START, d, CALL_TIMEOUT_MS);
        this.status = "ONGOING";
        fireMeetingState("ONGOING");
    }

    /** 主持人结束会议。返回后本地状态置 ENDED 并回调 onMeetingState。 */
    public void endMeeting(String meetingNo) {
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", meetingNo);
        channel.call(MessageType.END, d, CALL_TIMEOUT_MS);
        this.status = "ENDED";
        fireMeetingState("ENDED");
    }

    /** 更新"我在发什么"，并通知服务端广播给其他人。 */
    public void updateMediaState(MediaState state) {
        if (state == null) {
            return;
        }
        localState.set(state.isScreen(), state.isCamera(), state.isMic());
        ObjectNode d = SignalMessage.node();
        d.put("meetingNo", meetingNo);
        d.put("screen", state.isScreen());
        d.put("camera", state.isCamera());
        d.put("mic", state.isMic());
        channel.send(MessageType.MEDIA_STATE, d);
    }

    public void leave() {
        if (connected && !meetingNo.isEmpty()) {
            try {
                ObjectNode d = SignalMessage.node();
                d.put("meetingNo", meetingNo);
                channel.call(MessageType.LEAVE, d, 1000);
            } catch (RuntimeException e) {
                LOG.fine(() -> "LEAVE 未确认：" + e.getMessage());
            }
        }
        stopHeartbeat();
        connected = false;
        members.clear();
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            if (connected) {
                leave();
            }
        } catch (RuntimeException ignored) {
            // 关闭阶段不抛
        }
        stopHeartbeat();
        connected = false;
        UdpMediaSender s = sender;
        if (s != null) {
            s.stop();
        }
        DatagramSocket ds = udpSocket;
        if (ds != null) {
            ds.close();
        }
        AudioPlayer ap = audioPlayer;
        if (ap != null) {
            ap.stop();
        }
        channel.close();
        LOG.info("MediaClient 已关闭");
    }

    // ------------------------------------------------------------------ FrameSink（采集回调入口）

    @Override
    public void sendScreenFrame(byte[] jpeg) {
        if (jpeg != null && localPreview) {
            deliverLocalVideo(MediaType.SCREEN.code(), jpeg);
        }
        UdpMediaSender s = sender;
        if (s != null) {
            s.submit(MediaType.SCREEN.code(), jpeg);
        }
    }

    @Override
    public void sendCameraFrame(byte[] jpeg) {
        if (jpeg != null && localPreview) {
            deliverLocalVideo(MediaType.CAMERA.code(), jpeg);
        }
        UdpMediaSender s = sender;
        if (s != null) {
            s.submit(MediaType.CAMERA.code(), jpeg);
        }
    }

    /**
     * 本端自预览（主持人/开启摄像头麦克风的参会者）：把自己采集的屏幕/摄像头画面同时交给本机监听器显示，
     * 只在本机 UI 显示、不进入网络（服务端不回发发送者自己的帧；音频不回放，避免啸叫）。可用 media.localPreview=false 关闭。
     */
    private void deliverLocalVideo(byte mediaType, byte[] jpeg) {
        if (listeners.isEmpty()) {
            return;
        }
        VideoFrame f = new VideoFrame(memberId, mediaType, jpeg, System.currentTimeMillis());
        for (MediaListener l : listeners) {
            try {
                l.onVideoFrame(f);
            } catch (RuntimeException e) {
                LOG.fine(() -> "本地预览回调异常：" + e.getMessage());
            }
        }
    }

    @Override
    public void sendAudioFrame(byte[] pcm) {
        UdpMediaSender s = sender;
        if (s != null) {
            s.submit(MediaType.AUDIO_PCM.code(), pcm);
        }
    }

    @Override
    public void publishMediaState(boolean screen, boolean camera, boolean mic) {
        updateMediaState(new MediaState(screen, camera, mic));
    }

    // ------------------------------------------------------------------ 信令推送处理（读线程）

    private void handlePush(SignalMessage msg) {
        try {
            switch (msg.type()) {
                case MEMBER_JOINED -> {
                    MemberView mv = parseMember(msg.raw("member"));
                    if (mv != null) {
                        members.put(mv.memberId(), mv);
                        fireMembers();
                    }
                }
                case MEMBER_LEFT -> {
                    int id = (int) msg.num("memberId", -1);
                    if (id > 0) {
                        members.remove(id);
                        fireMembers();
                    }
                }
                case MEMBER_MEDIA_STATE -> {
                    int id = (int) msg.num("memberId", -1);
                    MemberView mv = members.get(id);
                    if (mv != null) {
                        boolean screen = msg.bool("screen", false);
                        boolean camera = msg.bool("camera", false);
                        boolean mic = msg.bool("mic", false);
                        members.put(id, mv.withMedia(screen, camera, mic));
                        fireMediaStateChanged(id, screen, camera, mic);
                        fireMembers();
                    }
                }
                case MEETING_STARTED -> {
                    status = "ONGOING";
                    fireMeetingState("ONGOING");
                }
                case MEETING_ENDED -> {
                    status = "ENDED";
                    fireMeetingState("ENDED");
                }
                case ERROR -> fireSignalError(msg.str("code", "ERROR"), msg.str("message", "服务端返回错误"));
                default -> {
                    // AUTH_OK / CREATE_OK / JOIN_OK / LEAVE_OK / MEMBER_LIST_OK / HEARTBEAT_ACK 由请求-响应配对消费，这里忽略
                }
            }
        } catch (RuntimeException e) {
            LOG.warning(() -> "处理推送 " + msg.type() + " 异常：" + e);
        }
    }

    private void handleClosed(String reason) {
        connected = false;
        stopHeartbeat();
        fireSignalError("SIGNALING_ERROR", reason == null ? "信令连接已断开" : reason);
    }

    // ------------------------------------------------------------------ UDP 接收（收线程）

    private void udpReceiveLoop(DatagramSocket ds) {
        byte[] buf = new byte[PacketCodec.MAX_DATAGRAM + 64];
        DatagramPacket p = new DatagramPacket(buf, buf.length);
        while (connected && !ds.isClosed()) {
            try {
                p.setLength(buf.length);
                ds.receive(p);
                PacketCodec.DecodedPacket dp = PacketCodec.decode(buf, p.getLength());
                if (dp == null) {
                    continue;
                }
                PacketHeader h = dp.header();
                if (h.mediaType() == MediaType.REGISTER.code()) {
                    continue;
                }
                if (h.senderId() == memberId) {
                    continue; // 自己发的不回放（单机双实例防自听）
                }
                if ((sweepTick.incrementAndGet() & 0x3F) == 0) {
                    reassembler.sweep(System.currentTimeMillis());
                }
                byte[] frame = reassembler.accept(h, dp.payload());
                if (frame == null) {
                    continue;
                }
                if (h.mediaType() == MediaType.AUDIO_PCM.code()) {
                    AudioPlayer ap = audioPlayer;
                    if (ap != null) {
                        ap.enqueue(h.senderId(), frame);
                    }
                    AudioFrame af = new AudioFrame(h.senderId(), frame, h.ts());
                    for (MediaListener l : listeners) {
                        l.onAudioFrame(af);
                    }
                } else {
                    VideoFrame vf = new VideoFrame(h.senderId(), h.mediaType(), frame, h.ts());
                    for (MediaListener l : listeners) {
                        l.onVideoFrame(vf);
                    }
                }
            } catch (IOException e) {
                if (connected && !ds.isClosed()) {
                    LOG.fine(() -> "UDP 接收异常：" + e.getMessage());
                }
            } catch (RuntimeException e) {
                LOG.warning(() -> "UDP 帧处理异常：" + e);
            }
        }
    }

    // ------------------------------------------------------------------ 心跳 / 通知

    private synchronized void startHeartbeat() {
        if (heartbeat != null) {
            return;
        }
        heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "media-heartbeat");
            t.setDaemon(true);
            return t;
        });
        heartbeat.scheduleAtFixedRate(() -> {
            try {
                if (!connected) {
                    return;
                }
                ObjectNode d = SignalMessage.node();
                d.put("ts", System.currentTimeMillis());
                channel.send(MessageType.HEARTBEAT, d);
                UdpMediaSender s = sender;
                if (s != null) {
                    s.setIds(roomId, memberId);
                    s.sendRegister();
                }
                reassembler.sweep(System.currentTimeMillis());
            } catch (RuntimeException e) {
                LOG.fine(() -> "心跳异常：" + e.getMessage());
            }
        }, 5, 5, TimeUnit.SECONDS);
    }

    private synchronized void stopHeartbeat() {
        if (heartbeat != null) {
            heartbeat.shutdownNow();
            heartbeat = null;
        }
    }

    private void fireMembers() {
        List<MemberView> snapshot = List.copyOf(members.values());
        for (MediaListener l : listeners) {
            try {
                l.onMembers(snapshot);
            } catch (RuntimeException e) {
                LOG.warning(() -> "onMembers 监听器异常：" + e);
            }
        }
    }

    private void fireMeetingState(String newStatus) {
        String no = this.meetingNo;
        for (MediaListener l : listeners) {
            try {
                l.onMeetingState(no, newStatus);
            } catch (RuntimeException e) {
                LOG.warning(() -> "onMeetingState 监听器异常：" + e);
            }
        }
    }

    private void fireMediaStateChanged(int id, boolean screen, boolean camera, boolean mic) {
        for (MediaListener l : listeners) {
            try {
                l.onMediaStateChanged(id, screen, camera, mic);
            } catch (RuntimeException e) {
                LOG.warning(() -> "onMediaStateChanged 监听器异常：" + e);
            }
        }
    }

    private void fireSignalError(String code, String message) {
        for (MediaListener l : listeners) {
            try {
                l.onSignalError(code, message);
            } catch (RuntimeException e) {
                LOG.warning(() -> "onSignalError 监听器异常：" + e);
            }
        }
    }

    // ------------------------------------------------------------------ JSON → 视图对象

    private static List<MemberView> parseMembers(JsonNode arr) {
        List<MemberView> list = new ArrayList<>();
        if (arr != null && arr.isArray()) {
            for (JsonNode n : arr) {
                MemberView mv = parseMember(n);
                if (mv != null) {
                    list.add(mv);
                }
            }
        }
        return list;
    }

    private static MemberView parseMember(JsonNode n) {
        if (n == null || !n.isObject()) {
            return null;
        }
        JsonNode media = n.path("media");
        return new MemberView(
                n.path("memberId").asInt(0),
                n.path("userId").asLong(0),
                n.path("memberName").asText(""),
                n.path("isHost").asBoolean(false),
                media.path("screen").asBoolean(false),
                media.path("camera").asBoolean(false),
                media.path("mic").asBoolean(false));
    }
}
