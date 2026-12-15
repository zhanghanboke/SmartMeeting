package com.wbu.smartmeeting.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FileUtil 单元测试：路径白名单（防目录穿越）+ 文本读写 + 大小/删除。
 */
class FileUtilTest {

    @Test
    @DisplayName("resolveSafe：正常相对路径解析到根目录内")
    void resolveSafeOk() {
        Path root = Path.of("C:/data/smartmeeting");
        assertEquals(Path.of("C:/data/smartmeeting/recordings/meeting_482930175.mp4"),
                FileUtil.resolveSafe(root, "recordings/meeting_482930175.mp4"));
        assertEquals(Path.of("C:/data/smartmeeting/minutes/meeting_482930175.txt"),
                FileUtil.resolveSafe(root, "minutes\\meeting_482930175.txt"));
    }

    @Test
    @DisplayName("resolveSafe：目录穿越 / 绝对路径 / 空路径一律拒绝（IO_ERROR）")
    void resolveSafeRejectsTraversal() {
        Path root = Path.of("C:/data/smartmeeting");
        for (String bad : new String[]{"../secret.txt", "recordings/../../secret.txt", "C:/Windows/win.ini",
                "/etc/passwd", "", "   ", null}) {
            BusinessException e = assertThrows(BusinessException.class, () -> FileUtil.resolveSafe(root, bad),
                    "应拒绝：" + bad);
            assertEquals(ErrorCode.IO_ERROR, e.getErrorCode());
        }
    }

    @Test
    @DisplayName("写读删：UTF-8 中文往返、自动建父目录、大小为字节数")
    void readWriteDelete(@TempDir Path tempDir) {
        Path file = tempDir.resolve("sub/minutes/meeting_482930175.txt");
        String content = "智能会议纪要\n【转写全文】\n[00:00:03] 大家好";
        assertDoesNotThrow(() -> FileUtil.writeString(file, content));
        assertTrue(FileUtil.sizeOf(file) > 0);
        assertEquals(content, FileUtil.readString(file));
        assertTrue(FileUtil.isUsable(file, 1));
        assertFalse(FileUtil.isUsable(file, FileUtil.sizeOf(file) + 1));
        assertTrue(FileUtil.deleteQuietly(file));
        assertFalse(FileUtil.deleteQuietly(file), "重复删除返回 false，不抛异常");
        assertEquals(0L, FileUtil.sizeOf(file));
        assertTrue(FileUtil.listFiles(tempDir.resolve("sub/minutes")).isEmpty());
    }

    @Test
    @DisplayName("initDirs：创建 recordings/ minutes/ logs/ tmp/")
    void initDirs() {
        FileUtil.initDirs();
        assertTrue(java.nio.file.Files.isDirectory(FileUtil.recordingsDir()));
        assertTrue(java.nio.file.Files.isDirectory(FileUtil.minutesDir()));
        assertTrue(java.nio.file.Files.isDirectory(FileUtil.logsDir()));
        assertTrue(java.nio.file.Files.isDirectory(FileUtil.tmpDir()));
        assertTrue(FileUtil.storageRoot().isAbsolute());
    }

    @Test
    @DisplayName("toRelative：根目录内文件转相对路径，根外返回 null")
    void toRelative() {
        Path root = FileUtil.storageRoot();
        Path in = root.resolve("minutes/meeting_482930175.txt");
        assertEquals("minutes/meeting_482930175.txt", FileUtil.toRelative(in));
        assertTrue(FileUtil.toRelative(Path.of("C:/Windows/win.ini")) == null);
        assertTrue(FileUtil.toRelative(null) == null);
    }

    @Test
    @DisplayName("阈值常量：录制裁定 50KB")
    void threshold() {
        assertEquals(50L * 1024L, FileUtil.MIN_RECORDING_BYTES);
    }

    @Test
    @DisplayName("listFiles：目录不存在返回空表，不抛异常")
    void listFilesMissingDir() {
        assertTrue(FileUtil.listFiles(Path.of("C:/definitely-not-exists-xyz")).isEmpty());
        List<Path> files = FileUtil.listFiles(null);
        assertTrue(files.isEmpty());
    }
}
