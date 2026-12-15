package com.wbu.smartmeeting.media;

import com.wbu.smartmeeting.util.Config;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 媒体子系统的配置门面（只做「键名约定 + 默认值」，取值统一委托 util.Config）。
 *
 * <p>存在的意义：media 包内二十多个类只认本类，配置来源（classpath 默认 → config.local.properties
 * → -Dsm.键名）与三级覆盖逻辑全部复用 util.Config 一处实现；将来换配置后端只改本类。</p>
 */
public final class MediaSettings {

    private static final MediaSettings INSTANCE = new MediaSettings();

    private MediaSettings() {
    }

    public static MediaSettings get() {
        return INSTANCE;
    }

    public String get(String key, String defaultValue) {
        return Config.get(key, defaultValue);
    }

    public int getInt(String key, int defaultValue) {
        return Config.getInt(key, defaultValue);
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        return Config.getBool(key, defaultValue);
    }

    /** storage.root（默认 "."，即工程根目录），返回绝对路径。 */
    public Path storageRoot() {
        return Paths.get(Config.get("storage.root", ".")).toAbsolutePath().normalize();
    }

    public String ffmpegPath() {
        return Config.get("ffmpeg.path", "ffmpeg");
    }

    public String ffprobePath() {
        return Config.get("ffprobe.path", "ffprobe");
    }
}
