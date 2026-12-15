package com.wbu.smartmeeting.media.record;

import com.wbu.smartmeeting.media.MediaSettings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 所有 FFmpeg 命令行的唯一拼装处（3 路采集 + 4 种录制变体）。
 *
 * <p>约定：返回的 List 直接喂 ProcessBuilder（第一个元素是可执行文件）。dshow 设备名<b>不加引号</b>——
 * 引号只在 cmd 里手测时才需要，ProcessBuilder 会原样传参，带引号反而找不到设备。</p>
 */
public final class FfmpegCommandBuilder {

    /** 录制主画面：铺满 1280x720、保持比例、补边。 */
    public static final String BG_FILTER =
            "scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2,setsar=1";
    /** 录制画中画：320x180 缩略。 */
    public static final String PA_FILTER =
            "scale=320:180:force_original_aspect_ratio=decrease,pad=320:180:(ow-iw)/2:(oh-ih)/2";

    private FfmpegCommandBuilder() {
    }

    private static String exe() {
        return MediaSettings.get().ffmpegPath();
    }

    private static List<String> base(String logLevel) {
        return new ArrayList<>(Arrays.asList(exe(), "-hide_banner", "-loglevel", logLevel));
    }

    // ------------------------------------------------------------ 采集（stdout 管道）

    /** 屏幕采集：gdigrab → mjpeg → pipe:1。 */
    public static List<String> screenCapture(int fps, int width) {
        List<String> c = base("error");
        c.add("-nostdin");
        c.addAll(Arrays.asList("-f", "gdigrab", "-framerate", String.valueOf(fps), "-i", "desktop",
                "-vf", "scale=" + width + ":-2", "-c:v", "mjpeg", "-q:v", "5", "-pix_fmt", "yuvj420p",
                "-f", "mjpeg", "pipe:1"));
        return c;
    }

    /** 摄像头采集：dshow → mjpeg → pipe:1（设备名不带引号）。 */
    public static List<String> cameraCapture(String deviceName, int width) {
        List<String> c = base("error");
        c.add("-nostdin");
        c.addAll(Arrays.asList("-f", "dshow", "-rtbufsize", "64M", "-i", "video=" + deviceName,
                "-vf", "scale=" + width + ":-2", "-c:v", "mjpeg", "-q:v", "7", "-pix_fmt", "yuvj420p",
                "-f", "mjpeg", "pipe:1"));
        return c;
    }

    /** 麦克风采集：dshow → s16le 16k 单声道 → pipe:1。 */
    public static List<String> micCapture(String deviceName) {
        List<String> c = base("error");
        c.add("-nostdin");
        c.addAll(Arrays.asList("-f", "dshow", "-i", "audio=" + deviceName,
                "-ac", "1", "-ar", "16000", "-f", "s16le", "pipe:1"));
        return c;
    }

    // ------------------------------------------------------------ 录制（落盘 mp4）

    /**
     * 录制命令（4 种变体由 cam/mic 两个布尔组合）。输入顺序：0=gdigrab 桌面，1=摄像头（可选），
     * 1 或 2=麦克风（可选）；音频下标动态算出，禁止手写下标。
     *
     * @param outFile 输出 mp4 路径（绝对或相对工作目录均可）
     */
    public static List<String> recording(String meetingNo, boolean cam, boolean mic,
                                         String cameraDevice, String micDevice, String outFile) {
        List<String> c = base("warning");
        c.add("-y");
        int nextIdx = 0;

        c.addAll(Arrays.asList("-f", "gdigrab", "-framerate", "15", "-i", "desktop"));
        nextIdx++; // 0 = desktop

        int camIdx = -1;
        if (cam) {
            c.addAll(Arrays.asList("-f", "dshow", "-rtbufsize", "64M", "-i", "video=" + cameraDevice));
            camIdx = nextIdx++;
        }
        int micIdx = -1;
        if (mic) {
            c.addAll(Arrays.asList("-f", "dshow", "-i", "audio=" + micDevice));
            micIdx = nextIdx;
        }

        if (cam) {
            String filter = "[0:v]" + BG_FILTER + "[bg];"
                    + "[" + camIdx + ":v]" + PA_FILTER + "[pa];"
                    + "[bg][pa]overlay=W-w-16:H-h-16[v]";
            c.addAll(Arrays.asList("-filter_complex", filter, "-map", "[v]"));
        } else {
            c.addAll(Arrays.asList("-vf", BG_FILTER, "-map", "0:v"));
        }
        if (mic) {
            c.addAll(Arrays.asList("-map", micIdx + ":a"));
        } else {
            c.add("-an");
        }

        c.addAll(Arrays.asList("-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-r", "15", "-g", "30"));
        if (mic) {
            c.addAll(Arrays.asList("-c:a", "aac", "-b:a", "96k", "-ar", "48000", "-ac", "1"));
        }
        c.addAll(Arrays.asList("-movflags", "+faststart", "-t", "7200", outFile));
        return c;
    }

    /** libx264 不可用时的回退（同一 mp4 容器，先保"能播"）。 */
    public static List<String> fallbackMpeg4(List<String> libx264Command) {
        List<String> c = new ArrayList<>(libx264Command);
        int i = c.indexOf("libx264");
        if (i >= 0) {
            c.set(i, "mpeg4");
            // -preset veryfast 对 mpeg4 无意义，替换为 -q:v 4
            int p = c.indexOf("-preset");
            if (p >= 0 && p + 1 < c.size()) {
                c.remove(p + 1);
                c.set(p, "-q:v");
                c.add(p + 1, "4");
            }
        }
        return c;
    }

    /** 从录制命令里取出输出文件路径（最后一参）。 */
    public static String outputOf(List<String> command) {
        return command.get(command.size() - 1);
    }

    /** 把命令行拼成一行可复制到 cmd 手测的字符串（只用于日志/排障，设备名此时补引号）。 */
    public static String toDisplay(List<String> command, int fromIndex) {
        StringBuilder sb = new StringBuilder();
        for (int i = fromIndex; i < command.size(); i++) {
            String a = command.get(i);
            if (a.contains(" ")) {
                sb.append('"').append(a).append('"');
            } else {
                sb.append(a);
            }
            if (i < command.size() - 1) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }
}
