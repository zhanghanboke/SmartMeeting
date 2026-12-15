package com.wbu.smartmeeting.media.record;

import com.wbu.smartmeeting.media.MediaSettings;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * 录制服务（只在主持人客户端用）：会议 ONGOING 时起 FFmpeg 录制进程，ENDED 时写 'q' 优雅落盘。
 *
 * <p>录的是"主持人端当前桌面"（gdigrab desktop）。输出 {@code <storage.root>/recordings/meeting_<会议号>.mp4}，
 * 文件校验通过（存在且 >50KB）才算成功。优雅停止：写 q → waitFor(8s) → 仍存活 taskkill /F /T /PID → waitFor(5s) → destroyForcibly。</p>
 */
public final class RecordingService {

    private static final Logger LOG = Logger.getLogger("media.record");
    public static final long MIN_VALID_BYTES = 50 * 1024;

    private volatile Process process;
    private volatile Thread logPump;
    private volatile boolean recording;
    private volatile long startedAt;
    private volatile String meetingNo;
    private volatile String relativePath;
    private volatile String absolutePath;
    private final StringBuilder errTail = new StringBuilder();
    private volatile String lastError = "";

    /** 相对 storage.root 的录制目录名。 */
    public static String recordingsDir() {
        return "recordings";
    }

    /** 某场会议录制文件的相对路径：recordings/meeting_<会议号>.mp4。 */
    public static String relativePathOf(String meetingNo) {
        return recordingsDir() + "/meeting_" + meetingNo + ".mp4";
    }

    public boolean isRecording() {
        Process p = process;
        return recording && p != null && p.isAlive();
    }

    public String currentMeetingNo() {
        return meetingNo;
    }

    public String currentRelativePath() {
        return relativePath;
    }

    /**
     * 启动录制（非阻塞）。已在录制时直接返回当前路径，不重复起进程。
     *
     * @param cameraDevice 可用的摄像头设备名（cam=true 时必填）
     * @param micDevice    可用的麦克风设备名（mic=true 时必填）
     */
    public synchronized RecordingResult start(String meetingNo, boolean cam, boolean mic,
                                              String cameraDevice, String micDevice) {
        if (isRecording()) {
            return new RecordingResult(true, relativePath, absolutePath, sizeOf(absolutePath), 0,
                    "已在录制中");
        }
        Path root = MediaSettings.get().storageRoot();
        Path dir = root.resolve(recordingsDir());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            return new RecordingResult(false, null, null, 0, 0, "无法创建录制目录：" + e.getMessage());
        }
        this.meetingNo = meetingNo;
        this.relativePath = relativePathOf(meetingNo);
        Path out = root.resolve(this.relativePath);
        this.absolutePath = out.toString();
        List<String> cmd = FfmpegCommandBuilder.recording(meetingNo, cam, mic, cameraDevice, micDevice, absolutePath);
        LOG.info(() -> "开始录制 meeting=" + meetingNo + " -> " + FfmpegCommandBuilder.toDisplay(cmd, 0));
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.directory(root.toFile());
            pb.redirectErrorStream(true);
            Process p = pb.start();
            this.process = p;
            this.recording = true;
            this.startedAt = System.currentTimeMillis();
            synchronized (errTail) {
                errTail.setLength(0);
            }
            lastError = "";
            Thread t = new Thread(() -> pumpOutput(p), "recording-log");
            t.setDaemon(true);
            t.start();
            this.logPump = t;
            return new RecordingResult(true, relativePath, absolutePath, 0, 0, "录制已开始");
        } catch (IOException e) {
            this.recording = false;
            this.process = null;
            return new RecordingResult(false, relativePath, absolutePath, 0, 0, "录制进程启动失败：" + e.getMessage());
        }
    }

    /**
     * 优雅停止并校验落盘（阻塞，最长约 8+5 秒；请勿在 JavaFX 应用线程直接调用，放 Task 里）。
     */
    public synchronized RecordingResult stopAndWait() {
        Process p = this.process;
        String rel = this.relativePath;
        String abs = this.absolutePath;
        long elapsed = startedAt == 0 ? 0 : System.currentTimeMillis() - startedAt;
        if (p == null) {
            this.recording = false;
            return new RecordingResult(false, rel, abs, sizeOf(abs), elapsed, "当前没有录制进程");
        }
        try {
            OutputStream os = p.getOutputStream();
            os.write("q\n".getBytes(Charset.defaultCharset()));
            os.flush();
        } catch (IOException e) {
            LOG.warning(() -> "向录制进程写 q 失败（可能已退出）：" + e.getMessage());
        }
        boolean exited = false;
        try {
            exited = p.waitFor(8, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!exited) {
            LOG.warning(() -> "录制进程 8s 未退出，执行 taskkill /F /T /PID " + p.pid());
            try {
                Process kill = new ProcessBuilder("taskkill", "/F", "/T", "/PID", String.valueOf(p.pid()))
                        .redirectErrorStream(true).start();
                kill.waitFor(5, TimeUnit.SECONDS);
            } catch (IOException | InterruptedException e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                LOG.warning(() -> "taskkill 失败：" + e.getMessage());
            }
            try {
                if (!p.waitFor(5, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                p.destroyForcibly();
            }
        }
        this.process = null;
        this.recording = false;

        long bytes = sizeOf(abs);
        if (abs == null || !Files.exists(Path.of(abs)) || bytes <= MIN_VALID_BYTES) {
            String msg = "录制文件无效或过小（" + bytes + " 字节），已置失败"
                    + (lastError.isEmpty() ? "" : "：" + lastError);
            LOG.warning(msg);
            return new RecordingResult(false, rel, abs, bytes, elapsed, msg);
        }
        LOG.info(() -> "录制已落盘：" + abs + "（" + bytes + " 字节，" + elapsed + "ms）");
        return new RecordingResult(true, rel, abs, bytes, elapsed, "录制文件已保存");
    }

    /** 取消一次录制（不校验、直接杀进程），用于异常兜底/退出清理。 */
    public synchronized void abort() {
        Process p = this.process;
        this.recording = false;
        this.process = null;
        if (p != null && p.isAlive()) {
            p.destroyForcibly();
        }
    }

    private void pumpOutput(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.defaultCharset()))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String text = line.trim();
                lastError = text;
                synchronized (errTail) {
                    if (errTail.length() > 2048) {
                        errTail.setLength(0);
                    }
                    errTail.append(text).append('\n');
                }
                LOG.warning(() -> "[recording] " + text);
            }
        } catch (IOException ignored) {
            // 进程被 terminate 时读线程抛异常，属正常
        }
    }

    private static long sizeOf(String path) {
        if (path == null) {
            return 0;
        }
        try {
            Path p = Path.of(path);
            return Files.exists(p) ? Files.size(p) : 0;
        } catch (IOException e) {
            return 0;
        }
    }

    /** 录制目录（绝对路径）。 */
    public static Path recordingsDirAbsolute() {
        return MediaSettings.get().storageRoot().resolve(recordingsDir());
    }

    /** 用 ffprobe 校验 mp4 是否可解析（返回时长秒；-1 表示不可解析/工具缺失）。 */
    public static double probeDurationSeconds(String absolutePath) {
        List<String> cmd = new ArrayList<>();
        cmd.add(MediaSettings.get().ffprobePath());
        cmd.add("-v");
        cmd.add("error");
        cmd.add("-show_entries");
        cmd.add("format=duration");
        cmd.add("-of");
        cmd.add("default=noprint_wrappers=1:nokey=1");
        cmd.add(absolutePath);
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), Charset.defaultCharset()).trim();
            if (!p.waitFor(10, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return -1;
            }
            if (p.exitValue() != 0 || out.isEmpty()) {
                return -1;
            }
            return Double.parseDouble(out.split("\\s+")[0]);
        } catch (IOException | NumberFormatException e) {
            return -1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return -1;
        }
    }
}
