package com.wbu.smartmeeting.media.capture;

import com.wbu.smartmeeting.media.MediaSettings;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 用 {@code ffmpeg -list_devices true -f dshow -i dummy} 探测本机 dshow 设备名（绝不硬编码中文设备名）。
 *
 * <p>选定规则：① config 的 media.camera.device / media.mic.device 非空则直接用（裁决 A14：可覆盖）；
 * ② 否则摄像头优先 "OBS Virtual Camera"、"ToDesk Camera"（本机 Integrated Camera 实测黑帧，裁决 A14），
 * 都没有再取第一个视频设备；③ 麦克风取第一个音频设备。</p>
 */
public final class DeviceDetector {

    private static final Logger LOG = Logger.getLogger("media.capture");
    private static final Pattern DEVICE = Pattern.compile("\"(.+?)\"\\s*\\((video|audio)\\)");

    private DeviceDetector() {
    }

    /** 探测设备（会起一次 ffmpeg 进程，约 0.5~1.5s；不要在 UI 线程调）。 */
    public static MediaDeviceInfo detect() {
        MediaSettings s = MediaSettings.get();
        String cfgCam = s.get("media.camera.device", "");
        String cfgMic = s.get("media.mic.device", "");

        List<String> videos = new ArrayList<>();
        List<String> audios = new ArrayList<>();
        String out = runListDevices();
        if (out != null) {
            Matcher m = DEVICE.matcher(out);
            while (m.find()) {
                String name = m.group(1).trim();
                if ("video".equals(m.group(2))) {
                    if (!videos.contains(name)) {
                        videos.add(name);
                    }
                } else if (!audios.contains(name)) {
                    audios.add(name);
                }
            }
        }

        String camera;
        if (!cfgCam.isEmpty()) {
            camera = cfgCam;
            if (!videos.contains(camera)) {
                videos.add(camera);
            }
        } else {
            camera = prefer(videos, "OBS Virtual Camera", "ToDesk Camera");
            if (camera == null && !videos.isEmpty()) {
                camera = videos.get(0);
            }
        }

        String mic;
        if (!cfgMic.isEmpty()) {
            mic = cfgMic;
            if (!audios.contains(mic)) {
                audios.add(mic);
            }
        } else {
            mic = audios.isEmpty() ? null : audios.get(0);
        }

        boolean camOk = camera != null && !camera.isEmpty();
        boolean micOk = mic != null && !mic.isEmpty();
        LOG.info("设备探测：camera=" + camera + "（候选 " + videos + "），mic=" + mic + "（候选 " + audios + "）");
        return new MediaDeviceInfo(camera, mic, camOk, micOk, List.copyOf(videos), List.copyOf(audios));
    }

    private static String prefer(List<String> names, String... preferred) {
        for (String p : preferred) {
            for (String n : names) {
                if (n.equalsIgnoreCase(p)) {
                    return n;
                }
            }
        }
        return null;
    }

    private static String runListDevices() {
        List<String> cmd = new ArrayList<>();
        cmd.add(MediaSettings.get().ffmpegPath());
        cmd.add("-hide_banner");
        cmd.add("-list_devices");
        cmd.add("true");
        cmd.add("-f");
        cmd.add("dshow");
        cmd.add("-i");
        cmd.add("dummy");
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            p = pb.start();
            String out = readAll(p.getInputStream(), Charset.defaultCharset());
            if (!p.waitFor(8, TimeUnit.SECONDS)) {
                p.destroyForcibly();
            }
            return out;
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            LOG.warning(() -> "设备探测失败（ffmpeg 可能不可用）：" + e.getMessage());
            return null;
        } finally {
            if (p != null && p.isAlive()) {
                p.destroyForcibly();
            }
        }
    }

    private static String readAll(InputStream in, Charset cs) throws IOException {
        return new String(in.readAllBytes(), cs == null ? StandardCharsets.UTF_8 : cs);
    }

    /** ffmpeg 是否可用（启动自检用）。 */
    public static boolean ffmpegAvailable() {
        try {
            Process p = new ProcessBuilder(MediaSettings.get().ffmpegPath(), "-version").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            boolean ok = p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0;
            if (!ok) {
                p.destroyForcibly();
            }
            return ok;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
