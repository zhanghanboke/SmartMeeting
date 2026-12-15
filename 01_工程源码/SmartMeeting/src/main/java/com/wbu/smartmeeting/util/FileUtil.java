package com.wbu.smartmeeting.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

/**
 * 文件工具：数据目录初始化 + 路径白名单（防目录穿越）+ 读写删辅助。
 *
 * <p>目录约定（00b 裁决 A5）：{@code storage.root} 默认=工程根目录，子目录
 * {@code recordings/ minutes/ logs/ tmp/}；数据库只存相对路径（如 {@code recordings/meeting_{会议号}.mp4}）。</p>
 */
public final class FileUtil {

    /** 录制文件可用性阈值：> 50KB 才被认为“有内容可转写”。 */
    public static final long MIN_RECORDING_BYTES = 50L * 1024L;

    public static final String DIR_RECORDINGS = "recordings";
    public static final String DIR_MINUTES = "minutes";
    public static final String DIR_LOGS = "logs";
    public static final String DIR_TMP = "tmp";

    private FileUtil() {
    }

    /** 存储根目录（绝对、规范化）。 */
    public static Path storageRoot() {
        String root = Config.get("storage.root", ".");
        try {
            return Paths.get(root).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            return Paths.get(".").toAbsolutePath().normalize();
        }
    }

    public static Path recordingsDir() {
        return storageRoot().resolve(DIR_RECORDINGS);
    }

    public static Path minutesDir() {
        return storageRoot().resolve(DIR_MINUTES);
    }

    public static Path logsDir() {
        return storageRoot().resolve(DIR_LOGS);
    }

    public static Path tmpDir() {
        return storageRoot().resolve(DIR_TMP);
    }

    /** 启动时创建 recordings/ minutes/ logs/ tmp/；失败只打印不抛（日志目录不可用不应阻断启动）。 */
    public static void initDirs() {
        for (Path dir : new Path[]{recordingsDir(), minutesDir(), logsDir(), tmpDir()}) {
            try {
                Files.createDirectories(dir);
            } catch (IOException e) {
                System.err.println("[FileUtil] 创建目录失败：" + dir + " -> " + e.getMessage());
            }
        }
    }

    /** 相对路径 -> 根目录内的绝对路径；越界（绝对路径 / .. 穿越）抛 BusinessException(IO_ERROR)。 */
    public static Path resolveSafe(String relative) {
        return resolveSafe(storageRoot(), relative);
    }

    /** 相对路径 -> 指定根目录内的绝对路径（白名单校验）。 */
    public static Path resolveSafe(Path root, String relative) {
        if (relative == null || relative.isBlank()) {
            throw new BusinessException(ErrorCode.IO_ERROR, "文件路径为空，无法定位文件");
        }
        String normalized = relative.trim().replace('\\', '/');
        if (normalized.startsWith("/") || normalized.contains(":")) {
            throw new BusinessException(ErrorCode.IO_ERROR, "非法的文件路径（不允许绝对路径）：" + relative);
        }
        Path rootAbs = root.toAbsolutePath().normalize();
        Path candidate;
        try {
            candidate = rootAbs.resolve(normalized).normalize();
        } catch (InvalidPathException e) {
            throw new BusinessException(ErrorCode.IO_ERROR, "非法的文件路径：" + relative);
        }
        if (!candidate.startsWith(rootAbs)) {
            throw new BusinessException(ErrorCode.IO_ERROR, "非法的文件路径（越界）：" + relative);
        }
        return candidate;
    }

    /** 绝对路径 -> 相对 storage.root 的路径（用 / 分隔，用于落库）；不在根内返回 null。 */
    public static String toRelative(Path file) {
        if (file == null) {
            return null;
        }
        Path root = storageRoot();
        Path abs = file.toAbsolutePath().normalize();
        if (!abs.startsWith(root)) {
            return null;
        }
        return root.relativize(abs).toString().replace('\\', '/');
    }

    /** 文件大小（字节）；不存在或目录返回 0。 */
    public static long sizeOf(Path file) {
        try {
            return (file != null && Files.isRegularFile(file)) ? Files.size(file) : 0L;
        } catch (IOException e) {
            return 0L;
        }
    }

    /** 文件存在且大小 > 阈值。 */
    public static boolean isUsable(Path file, long minBytes) {
        return file != null && Files.isRegularFile(file) && sizeOf(file) >= minBytes;
    }

    /** 安静删除（不存在/失败都不抛）。 */
    public static boolean deleteQuietly(Path file) {
        if (file == null) {
            return false;
        }
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            return false;
        }
    }

    /** UTF-8 读文本；失败抛 BusinessException(IO_ERROR)。 */
    public static String readString(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.IO_ERROR, "读取文件失败：" + file.getFileName(), e);
        }
    }

    /** UTF-8 写文本（自动建父目录，覆盖写）；失败抛 BusinessException(IO_ERROR)。 */
    public static void writeString(Path file, String content) {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, content == null ? "" : content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.IO_ERROR, "写入文件失败：" + file.getFileName(), e);
        }
    }

    /** 列出目录下的常规文件（目录不存在返回空表）。 */
    public static List<Path> listFiles(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
