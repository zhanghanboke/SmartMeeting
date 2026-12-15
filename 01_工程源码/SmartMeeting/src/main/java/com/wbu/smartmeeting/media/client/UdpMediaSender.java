package com.wbu.smartmeeting.media.client;

import com.wbu.smartmeeting.media.protocol.MediaType;
import com.wbu.smartmeeting.media.protocol.PacketCodec;
import com.wbu.smartmeeting.media.protocol.PacketHeader;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * UDP 发送器：每路媒体一个容量 3 的有界队列（满则丢旧帧，保实时不保完整），单个发送线程轮询三路，
 * 按 1200B 分片发给服务端。帧序号每路独立自增。
 */
public final class UdpMediaSender {

    private static final Logger LOG = Logger.getLogger("media.client");
    private static final int QUEUE_CAPACITY = 3;

    private final DatagramSocket socket;
    private final InetSocketAddress server;
    private final Map<Byte, BlockingQueue<byte[]>> queues = new LinkedHashMap<>();
    private final Map<Byte, AtomicInteger> frameSeqs = new LinkedHashMap<>();
    private final Object signal = new Object();
    private final ExecutorService executor;

    private volatile int roomId;
    private volatile int senderId;
    private volatile boolean running = true;

    public UdpMediaSender(DatagramSocket socket, InetSocketAddress server) {
        this.socket = socket;
        this.server = server;
        for (byte t : new byte[]{MediaType.SCREEN.code(), MediaType.CAMERA.code(), MediaType.AUDIO_PCM.code()}) {
            queues.put(t, new ArrayBlockingQueue<>(QUEUE_CAPACITY));
            frameSeqs.put(t, new AtomicInteger(0));
        }
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "udp-media-sender");
            t.setDaemon(true);
            return t;
        });
        this.executor.submit(this::loop);
    }

    /** JOIN_OK / CREATE_OK 之后填房间号与成员号；为 0 时丢弃所有帧（还没入会）。 */
    public void setIds(int roomId, int senderId) {
        this.roomId = roomId;
        this.senderId = senderId;
    }

    public boolean ready() {
        return roomId != 0 && senderId != 0;
    }

    /** 非阻塞入队；队满丢最旧一帧再入。 */
    public void submit(byte mediaType, byte[] payload) {
        if (!running || !ready() || payload == null) {
            return;
        }
        BlockingQueue<byte[]> q = queues.get(mediaType);
        if (q == null) {
            return;
        }
        if (!q.offer(payload)) {
            q.poll();
            q.offer(payload);
        }
        synchronized (signal) {
            signal.notifyAll();
        }
    }

    /** 发一个 REGISTER 注册包（空负载），让服务端记住本成员的 UDP 源地址。 */
    public void sendRegister() {
        if (!running || !ready()) {
            return;
        }
        try {
            byte[] pkt = PacketCodec.registerPacket(roomId, senderId, System.currentTimeMillis());
            socket.send(new DatagramPacket(pkt, pkt.length, server));
        } catch (IOException e) {
            LOG.warning(() -> "发送 REGISTER 失败：" + e.getMessage());
        }
    }

    private void loop() {
        while (running) {
            boolean did = false;
            for (Map.Entry<Byte, BlockingQueue<byte[]>> e : queues.entrySet()) {
                byte[] payload = e.getValue().poll();
                if (payload != null) {
                    sendFrame(e.getKey(), payload);
                    did = true;
                }
            }
            if (!did) {
                synchronized (signal) {
                    try {
                        signal.wait(20);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }
    }

    private void sendFrame(byte mediaType, byte[] payload) {
        if (!ready()) {
            return;
        }
        AtomicInteger seq = frameSeqs.get(mediaType);
        if (seq == null) {
            return;
        }
        int frameSeq = seq.getAndIncrement();
        PacketHeader proto = new PacketHeader(mediaType, roomId, senderId, frameSeq, 0, 1, System.currentTimeMillis());
        List<byte[]> datagrams;
        try {
            datagrams = PacketCodec.encodeFragments(proto, payload);
        } catch (RuntimeException ex) {
            LOG.warning(() -> "组包失败（丢弃该帧）：" + ex.getMessage());
            return;
        }
        for (byte[] d : datagrams) {
            try {
                socket.send(new DatagramPacket(d, d.length, server));
            } catch (IOException ex) {
                LOG.fine(() -> "UDP 发送失败：" + ex.getMessage());
                return;
            }
        }
    }

    public void stop() {
        running = false;
        synchronized (signal) {
            signal.notifyAll();
        }
        executor.shutdownNow();
    }
}
