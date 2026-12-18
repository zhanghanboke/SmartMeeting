package com.wbu.smartmeeting.media.capture;

import com.wbu.smartmeeting.media.record.FfmpegCommandBuilder;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

/**
 * FFmpeg 采集进程的抽象骨架（模板方法）。
 *
 * <p>{@link #start()} 固定流程：拼命令 → 起进程 → 起 stdout 读线程（不断调 {@link #parseStdout}）
 * → 起 stderr 读线程（记日志 + 识别设备错误关键词 → 回调 onCaptureFailed）；{@link #stop()} 统一
 * 先 destroy 再 destroyForcibly。子类只决定两件事：命令长什么样（{@link #buildCommand()}）、
 * 字节流怎么切帧（{@link #parseStdout}）。</p>
 */
public abstract class AbstractFfmpegCapture implements MediaCapture {

    private static final String[] FATAL_KEYWORDS = {
            "could not find video device", "could not find audio device", "device or resource busy",
            "i/o error", "no such device", "unknown encoder", "error opening input", "failed to capture",
            "impossible to open", "access is denied", "cannot open", "error initializing output"
    };

    protected final Logger log = Logger.getLogger("media.capture");

    private final String deviceName;
    private volatile MediaCaptureListener listener = new MediaCaptureListener() {
    };
    private volatile Process process;
    private volatile boolean running;
    private volatile boolean stopping;
    private final AtomicBoolean failNotified = new AtomicBoolean(false);
    private final StringBuilder errTail = new StringBuilder();
    private volatile String lastError = "";

    protected AbstractFfmpegCapture(String deviceName) {
        this.deviceName = deviceName;
    }

    /** 子类实现：完整命令行（可直接喂 ProcessBuilder）。 */
    protected abstract List<String> buildCommand();

    /** 子类实现：消费一段 stdout 字节，切出帧后回调 {@link #listener()}。 */
    protected abstract void parseStdout(byte[] buf, int len);

    protected MediaCaptureListener listener() {
        return listener;
    }

    @Override
    public void setListener(MediaCaptureListener listener) {
        this.listener = listener == null ? new MediaCaptureListener() {
        } : listener;
    }

    @Override
    public String getDeviceName() {
        return deviceName;
    }

    @Override
    public boolean isRunning() {
        Process p = process;
        return running && p != null && p.isAlive();
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        List<String> cmd = buildCommand();
        log.info(() -> "启动采集 " + deviceName + " -> " + FfmpegCommandBuilder.toDisplay(cmd, 0));
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(false);
            Process p = pb.start();
            process = p;
            running = true;
            stopping = false;
            failNotified.set(false);
            lastError = "";
            synchronized (errTail) {
                errTail.setLength(0);
            }
            Thread out = new Thread(() -> pumpStdout(p), "cap-out-" + deviceName);
            out.setDaemon(true);
            out.start();
            Thread err = new Thread(() -> pumpStderr(p), "cap-err-" + deviceName);
            err.setDaemon(true);
            err.start();
        } catch (IOException e) {
            running = false;
            fail("采集进程启动失败：" + e.getMessage());
        }
    }

    @Override
    public synchronized void stop() {
        boolean wasRunning = running;
        stopping = true;
        running = false;
        Process p = process;
        process = null;
        if (p != null) {
            p.destroy();
            try {
                if (!p.waitFor(2, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                p.destroyForcibly();
            }
        }
        if (wasRunning) {
            listener.onCaptureStopped(deviceName);
        }
    }

    private void pumpStdout(Process p) {
        byte[] buf = new byte[65536];
        try (InputStream in = p.getInputStream()) {
            int n;
            while ((n = in.read(buf)) > 0) {
                try {
                    parseStdout(buf, n);
                } catch (RuntimeException e) {
                    log.warning(() -> "[" + deviceName + "] 切帧异常：" + e);
                }
            }
        } catch (IOException e) {
            if (!stopping) {
                lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            }
        }
        // stdout 关闭 == 进程基本结束
        int code;
        try {
            code = p.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            code = -1;
        }
        if (process == p && running && !stopping) {
            // 仅当退出的正是"当前"采集进程时才报失败：快速 stop()→start() 后，旧进程的退出回调不能误杀新进程
            running = false;
            fail("采集进程异常退出（exit=" + code + "）" + (lastError.isEmpty() ? "" : "：" + lastError));
        }
    }

    private void pumpStderr(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), Charset.defaultCharset()))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String text = line.trim();
                lastError = text;
                synchronized (errTail) {
                    if (errTail.length() > 4096) {
                        errTail.setLength(0);
                    }
                    errTail.append(text).append('\n');
                }
                log.warning(() -> "[" + deviceName + "] " + text);
                if (process == p && running && isFatal(text)) {
                    // 同上：旧进程的 stderr 残余行不能触发新进程的失败回调
                    fail(text);
                }
            }
        } catch (IOException ignored) {
            // 进程被 destroy 时读线程会抛，属正常
        }
    }

    private boolean isFatal(String line) {
        String s = line.toLowerCase(Locale.ROOT);
        for (String k : FATAL_KEYWORDS) {
            if (s.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private void fail(String rawMessage) {
        if (!failNotified.compareAndSet(false, true)) {
            return;
        }
        running = false;
        stopping = true; // 不让 pumpStdout 再报一次
        Process p = process;
        if (p != null && p.isAlive()) {
            p.destroy();
        }
        String friendly = friendly(rawMessage);
        log.warning(() -> "[" + deviceName + "] 采集失败：" + friendly + " | raw=" + rawMessage);
        listener.onCaptureFailed(deviceName, friendly);
    }

    private String friendly(String rawMessage) {
        String s = rawMessage == null ? "" : rawMessage.toLowerCase(Locale.ROOT);
        if (s.contains("busy")) {
            return "设备被其他程序占用（" + deviceName + "）";
        }
        if (s.contains("could not find") || s.contains("no such device") || s.contains("cannot open") && s.contains("find")) {
            return "未找到设备（" + deviceName + "）";
        }
        if (s.contains("gdigrab") || s.contains("failed to capture")) {
            return "屏幕采集失败（可能处于远程桌面或无捕获权限）";
        }
        return "设备不可用（" + deviceName + "）";
    }

    /** 最近一段 stderr，排障用。 */
    public String errorTail() {
        synchronized (errTail) {
            return errTail.toString();
        }
    }
}
