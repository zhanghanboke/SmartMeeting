package com.wbu.smartmeeting.media;

import com.wbu.smartmeeting.media.record.FfmpegCommandBuilder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 3 路采集 + 4 种录制变体的命令行拼装（不真起进程）。 */
class FfmpegCommandBuilderTest {

    private static final String OUT = "recordings/meeting_482930175.mp4";
    private static final String CAM = "OBS Virtual Camera";
    private static final String MIC = "麦克风阵列 (2- Realtek(R) Audio)";

    @Test
    void 屏幕采集命令() {
        List<String> c = FfmpegCommandBuilder.screenCapture(8, 1280);
        assertTrue(c.contains("gdigrab"));
        assertTrue(c.contains("desktop"));
        assertTrue(c.contains("-nostdin"));
        assertTrue(c.contains("-loglevel"));
        assertTrue(c.contains("scale=1280:-2"));
        assertTrue(c.contains("mjpeg"));
        assertEquals("pipe:1", c.get(c.size() - 1));
        assertEquals("5", c.get(c.indexOf("-q:v") + 1));
        assertEquals("8", c.get(c.indexOf("-framerate") + 1));
    }

    @Test
    void 摄像头采集命令_设备名是单参数且不带引号() {
        List<String> c = FfmpegCommandBuilder.cameraCapture(CAM, 640);
        assertTrue(c.contains("video=OBS Virtual Camera"), "整串作为一个参数，不能带引号");
        assertFalse(c.stream().anyMatch(s -> s.startsWith("\"")), "任何参数都不应以引号开头");
        assertEquals("64M", c.get(c.indexOf("-rtbufsize") + 1));
        assertEquals("7", c.get(c.indexOf("-q:v") + 1));
        assertEquals("scale=640:-2", c.get(c.indexOf("-vf") + 1));
    }

    @Test
    void 麦克风采集命令_中文设备名与16k单声道() {
        List<String> c = FfmpegCommandBuilder.micCapture(MIC);
        assertTrue(c.contains("audio=麦克风阵列 (2- Realtek(R) Audio)"));
        assertTrue(c.contains("16000"));
        assertTrue(c.contains("s16le"));
        assertEquals("1", c.get(c.indexOf("-ac") + 1));
        assertEquals("pipe:1", c.get(c.size() - 1));
    }

    @Test
    void 录制_全设备_含画中画与音频() {
        List<String> c = FfmpegCommandBuilder.recording("482930175", true, true, CAM, MIC, OUT);
        String joined = String.join(" ", c);
        assertTrue(c.contains("-filter_complex"));
        assertEquals("[v]", c.get(c.indexOf("-map") + 1));
        assertTrue(c.contains("2:a"), "输入顺序 0=桌面 1=摄像头 2=麦克风 → 音频下标 2:a");
        assertTrue(joined.contains("scale=1280:720:force_original_aspect_ratio=decrease"));
        assertTrue(joined.contains("scale=320:180:force_original_aspect_ratio=decrease"));
        assertTrue(joined.contains("overlay=W-w-16:H-h-16"));
        assertTrue(c.contains("libx264"));
        assertTrue(c.contains("veryfast"));
        assertTrue(c.contains("yuv420p"));
        assertTrue(c.contains("+faststart"));
        assertTrue(c.contains("aac"));
        assertTrue(c.contains("96k"));
        assertTrue(c.contains("48000"));
        assertEquals(OUT, c.get(c.size() - 1));
        assertFalse(c.contains("-nostdin"), "录制进程要收 q，不能带 -nostdin");
        assertEquals("7200", c.get(c.indexOf("-t") + 1));
    }

    @Test
    void 录制_无摄像头_音频下标变1a() {
        List<String> c = FfmpegCommandBuilder.recording("482930175", false, true, null, MIC, OUT);
        assertFalse(c.contains("-filter_complex"));
        assertTrue(c.contains("-vf"));
        assertEquals("0:v", c.get(c.indexOf("-map") + 1));
        assertTrue(c.contains("1:a"));
    }

    @Test
    void 录制_无麦克风_an无音频编码参数() {
        List<String> c = FfmpegCommandBuilder.recording("482930175", true, false, CAM, null, OUT);
        assertTrue(c.contains("-an"));
        assertFalse(c.contains("-c:a"));
        assertFalse(c.contains("aac"));
    }

    @Test
    void 录制_仅屏幕_只有一个输入() {
        List<String> c = FfmpegCommandBuilder.recording("482930175", false, false, null, null, OUT);
        assertTrue(c.contains("-an"));
        assertTrue(c.contains("-vf"));
        assertFalse(c.contains("-filter_complex"));
        assertEquals(1, c.stream().filter("-i"::equals).count());
    }

    @Test
    void libx264不可用时回退mpeg4() {
        List<String> c = FfmpegCommandBuilder.recording("482930175", true, true, CAM, MIC, OUT);
        List<String> fb = FfmpegCommandBuilder.fallbackMpeg4(c);
        assertTrue(fb.contains("mpeg4"));
        assertFalse(fb.contains("libx264"));
        assertFalse(fb.contains("-preset"));
        assertEquals(OUT, fb.get(fb.size() - 1));
    }
}
