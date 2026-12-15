package com.wbu.smartmeeting.media.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * 远端音频播放：16kHz / 16bit / 单声道 / 小端，SourceDataLine。
 *
 * <p>每 20ms（640B）一轮：把最近 300ms 内仍在说话的 sender 的帧各取一帧相加（short 饱和截断）写出；
 * 没有活跃源就写静音保持时钟（避免声卡欠载爆音）。单机双实例演示建议把 media.audio.playback 设为 false，
 * 否则 A 的麦克风 → B 的喇叭 → A 的麦克风 会回授啸叫。</p>
 */
public final class AudioPlayer {

    private static final Logger LOG = Logger.getLogger("media.audio");
    public static final int SAMPLE_RATE = 16000;
    public static final int BYTES_PER_FRAME = 640; // 20ms
    private static final int SAMPLES = BYTES_PER_FRAME / 2;
    private static final long ACTIVE_MS = 300;
    private static final int MAX_QUEUE_PER_SENDER = 10;

    private final boolean enabled;
    private final Map<Integer, Deque<byte[]>> queues = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastSeen = new ConcurrentHashMap<>();

    private volatile SourceDataLine line;
    private volatile Thread thread;
    private volatile boolean running;

    public AudioPlayer(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isRunning() {
        return running;
    }

    /** 打开声卡并起播放线程（幂等）；enabled=false 或没有可用声卡时静默降级为只收不放。 */
    public synchronized void start() {
        if (!enabled || running) {
            return;
        }
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
            SourceDataLine l = (SourceDataLine) AudioSystem.getLine(info);
            l.open(format, BYTES_PER_FRAME * 4);
            l.start();
            this.line = l;
            this.running = true;
            Thread t = new Thread(this::loop, "audio-player");
            t.setDaemon(true);
            t.start();
            this.thread = t;
            LOG.info("音频播放已启动（16kHz/16bit/mono）");
        } catch (Exception e) {
            LOG.warning(() -> "音频播放不可用（只收不放）：" + e.getMessage());
            this.running = false;
        }
    }

    /** 收到远端一帧 20ms PCM 就丢进来（非阻塞）。 */
    public void enqueue(int senderId, byte[] pcm) {
        if (!enabled || pcm == null || pcm.length < BYTES_PER_FRAME) {
            return;
        }
        Deque<byte[]> q = queues.computeIfAbsent(senderId, k -> new LinkedList<>());
        synchronized (q) {
            if (q.size() >= MAX_QUEUE_PER_SENDER) {
                q.pollFirst();
            }
            q.addLast(pcm);
        }
        lastSeen.put(senderId, System.currentTimeMillis());
    }

    private void loop() {
        byte[] out = new byte[BYTES_PER_FRAME];
        short[] mix = new short[SAMPLES];
        long next = System.currentTimeMillis();
        while (running) {
            long now = System.currentTimeMillis();
            Arrays.fill(mix, (short) 0);
            for (Map.Entry<Integer, Long> e : lastSeen.entrySet()) {
                if (now - e.getValue() > ACTIVE_MS) {
                    continue;
                }
                Deque<byte[]> q = queues.get(e.getKey());
                if (q == null) {
                    continue;
                }
                byte[] frame;
                synchronized (q) {
                    frame = q.pollFirst();
                }
                if (frame == null || frame.length < BYTES_PER_FRAME) {
                    continue;
                }
                for (int i = 0; i < SAMPLES; i++) {
                    short v = (short) ((frame[i * 2] & 0xFF) | (frame[i * 2 + 1] << 8));
                    int s = mix[i] + v;
                    mix[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, s));
                }
            }
            for (int i = 0; i < SAMPLES; i++) {
                out[i * 2] = (byte) (mix[i] & 0xFF);
                out[i * 2 + 1] = (byte) ((mix[i] >> 8) & 0xFF);
            }
            SourceDataLine l = this.line;
            if (l != null) {
                try {
                    l.write(out, 0, out.length);
                } catch (Exception ex) {
                    LOG.warning(() -> "写声卡失败：" + ex.getMessage());
                }
            }
            next += 20;
            long sleep = next - System.currentTimeMillis();
            if (sleep > 1) {
                try {
                    Thread.sleep(sleep);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            } else if (sleep < -200) {
                next = System.currentTimeMillis(); // 落后太多就重新对齐时钟
            }
        }
    }

    public synchronized void stop() {
        running = false;
        Thread t = thread;
        if (t != null) {
            t.interrupt();
            thread = null;
        }
        SourceDataLine l = this.line;
        this.line = null;
        if (l != null) {
            try {
                l.stop();
                l.flush();
                l.close();
            } catch (Exception ignored) {
                // 关就关了
            }
        }
        queues.clear();
        lastSeen.clear();
    }
}
