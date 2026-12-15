package com.wbu.smartmeeting.media.client;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wbu.smartmeeting.media.protocol.MessageType;
import com.wbu.smartmeeting.media.protocol.SignalMessage;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * TCP 信令通道：一行一条 JSON（NDJSON），独立读线程；请求按 seq 与响应配对（CompletableFuture）。
 *
 * <p>约定：seq>0 且命中 pending 表 → 作为某次请求的响应；其余（seq=0 的服务端推送）走 onMessage。</p>
 */
public final class SignalingChannel {

    private static final Logger LOG = Logger.getLogger("media.client");

    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;
    private Thread reader;

    private final AtomicLong seqGen = new AtomicLong(0);
    private final ConcurrentHashMap<Long, CompletableFuture<SignalMessage>> pending = new ConcurrentHashMap<>();

    private volatile Consumer<SignalMessage> onMessage = m -> {
    };
    private volatile Consumer<String> onClosed = reason -> {
    };
    private volatile boolean closed;

    public void setOnMessage(Consumer<SignalMessage> onMessage) {
        this.onMessage = onMessage == null ? m -> {
        } : onMessage;
    }

    public void setOnClosed(Consumer<String> onClosed) {
        this.onClosed = onClosed == null ? r -> {
        } : onClosed;
    }

    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    /** 连接服务端（阻塞最多 timeoutMs）；失败抛 MediaException(MEDIA_SERVER_UNAVAILABLE)。 */
    public void connect(String host, int port, int timeoutMs) {
        try {
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setTcpNoDelay(true);
            this.socket = s;
            this.in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            this.out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            this.closed = false;
            this.reader = new Thread(this::readLoop, "signaling-reader");
            this.reader.setDaemon(true);
            this.reader.start();
            LOG.info(() -> "信令已连接 " + host + ":" + port);
        } catch (IOException e) {
            throw new MediaException("MEDIA_SERVER_UNAVAILABLE", "连接会议服务失败（" + host + ":" + port + "）：" + e.getMessage(), e);
        }
    }

    /** 发一条不等响应的消息（推送类：START/END/MEDIA_STATE/HEARTBEAT）。 */
    public void send(MessageType type, ObjectNode data) {
        try {
            writeLine(SignalMessage.of(type, 0L, data).toJson());
        } catch (IOException e) {
            LOG.warning(() -> "信令发送失败 " + type + "：" + e.getMessage());
        }
    }

    /**
     * 发一条请求并等响应（按 seq 配对）。响应为 ERROR 时抛 MediaException(code, message)；超时抛 MediaException(TIMEOUT)。
     */
    public SignalMessage call(MessageType type, ObjectNode data, long timeoutMs) {
        long seq = seqGen.incrementAndGet();
        CompletableFuture<SignalMessage> future = new CompletableFuture<>();
        pending.put(seq, future);
        try {
            writeLine(SignalMessage.of(type, seq, data).toJson());
        } catch (IOException e) {
            pending.remove(seq);
            throw new MediaException("SIGNALING_ERROR", "发送 " + type + " 失败：" + e.getMessage(), e);
        }
        try {
            SignalMessage resp = future.get(timeoutMs, TimeUnit.MILLISECONDS);
            if (resp.type() == MessageType.ERROR) {
                throw new MediaException(resp.str("code", "ERROR"), resp.str("message", "服务端返回错误"));
            }
            return resp;
        } catch (TimeoutException e) {
            pending.remove(seq);
            throw new MediaException("TIMEOUT", "等待服务端响应超时（" + type + "）");
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            if (c instanceof MediaException me) {
                throw me;
            }
            throw new MediaException("SIGNALING_ERROR", "信令失败：" + (c == null ? e.getMessage() : c.getMessage()), c);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            pending.remove(seq);
            throw new MediaException("SIGNALING_ERROR", "等待响应被中断");
        }
    }

    private void writeLine(String line) throws IOException {
        BufferedWriter w = this.out;
        if (w == null || closed) {
            throw new IOException("信令通道已关闭");
        }
        synchronized (this) {
            w.write(line);
            w.write('\n');
            w.flush();
        }
    }

    private void readLoop() {
        String reason = "服务端关闭了连接";
        try {
            String line;
            while ((line = in.readLine()) != null) {
                SignalMessage msg = SignalMessage.fromJson(line);
                if (msg == null) {
                    LOG.warning("收到无法解析的信令行，已忽略");
                    continue;
                }
                if (msg.seq() > 0) {
                    CompletableFuture<SignalMessage> f = pending.remove(msg.seq());
                    if (f != null) {
                        f.complete(msg);
                        continue;
                    }
                }
                try {
                    onMessage.accept(msg);
                } catch (RuntimeException e) {
                    LOG.warning(() -> "处理信令 " + msg.type() + " 时监听器抛异常：" + e);
                }
            }
        } catch (IOException e) {
            if (!closed) {
                reason = "信令连接中断：" + e.getMessage();
            }
        } finally {
            closed = true;
            for (Long seq : pending.keySet()) {
                CompletableFuture<SignalMessage> f = pending.remove(seq);
                if (f != null) {
                    f.completeExceptionally(new MediaException("SIGNALING_ERROR", reason));
                }
            }
            try {
                onClosed.accept(reason);
            } catch (RuntimeException ignored) {
                // 忽略回调异常
            }
        }
    }

    /** 主动关闭（幂等）。 */
    public void close() {
        closed = true;
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
            // 关就关了
        }
        for (Long seq : pending.keySet()) {
            CompletableFuture<SignalMessage> f = pending.remove(seq);
            if (f != null) {
                f.completeExceptionally(new MediaException("SIGNALING_ERROR", "通道已关闭"));
            }
        }
    }
}
