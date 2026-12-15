package com.wbu.smartmeeting.whisper;

import com.wbu.smartmeeting.util.Config;
import com.wbu.smartmeeting.util.FileUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * WhisperProcessManager 的“不真的拉进程”部分：解释器解析、健康检查地址、端口推导。
 *
 * <p>⚠ 这里不调用 {@link WhisperProcessManager#ensureRunning()}——它会真的起 python 子进程；
 * 拉起逻辑由运行说明里的手测覆盖。</p>
 */
class WhisperProcessManagerTest {

    @AfterEach
    void restoreConfig() {
        Config.reload();
    }

    @Test
    @DisplayName("healthUrl / resolvePort：由 whisper.baseUrl 推导，去掉 /v1 与多余斜杠")
    void healthUrlAndPort() {
        Config.set("whisper.baseUrl", "http://127.0.0.1:8790");
        assertEquals("http://127.0.0.1:8790/health", WhisperProcessManager.healthUrl());
        assertEquals(8790, WhisperProcessManager.resolvePort());

        Config.set("whisper.baseUrl", "http://127.0.0.1:8790/v1/");
        assertEquals("http://127.0.0.1:8790/health", WhisperProcessManager.healthUrl());
        assertEquals(8790, WhisperProcessManager.resolvePort());

        Config.set("whisper.baseUrl", "http://127.0.0.1:9123/v1");
        assertEquals("http://127.0.0.1:9123/health", WhisperProcessManager.healthUrl());
        assertEquals(9123, WhisperProcessManager.resolvePort());

        Config.set("whisper.baseUrl", "not-a-url");
        assertEquals(8790, WhisperProcessManager.resolvePort(), "无法解析端口时回落 8790");
    }

    @Test
    @DisplayName("resolvePythonExe：配置留空或裸命令时优先工程内虚拟环境；配了存在的相对路径则用它")
    void resolvePythonExe() {
        String resolved = WhisperProcessManager.resolvePythonExe();
        Path venv = FileUtil.storageRoot().resolve("tools/whisper/.venv/Scripts/python.exe");
        assertTrue(Files.isRegularFile(venv), "本机应存在工程内虚拟环境：" + venv);
        // config.local.properties 已显式配了相对路径（或留空时自动探测），两种情形都应落到同一个解释器
        assertEquals(venv.toAbsolutePath().toString(), resolved, "应解析为工程内 .venv 的 python.exe：" + resolved);

        // 配一个不存在的路径：不应抛异常，回落为自动探测到的 venv 解释器
        Config.set("whisper.pythonExe", "tools/whisper/.venv/Scripts/not-exists-python.exe");
        assertEquals(venv.toAbsolutePath().toString(), WhisperProcessManager.resolvePythonExe());

        // 配裸命令：若存在 .venv 仍优先 .venv（系统 python 没装 faster-whisper）
        Config.set("whisper.pythonExe", "python");
        assertEquals(venv.toAbsolutePath().toString(), WhisperProcessManager.resolvePythonExe());
    }

    @Test
    @DisplayName("health()：不抛异常（服务未启动时返回 false，启动后返回 true）")
    void healthDoesNotThrow() {
        // 不断言必须为 true（无服务环境应为 false），只断言“探测本身安全、不抛异常”
        boolean health = WhisperProcessManager.health();
        System.out.println("[WhisperProcessManagerTest] 当前 " + WhisperProcessManager.healthUrl() + " health=" + health);
    }

    @Test
    @DisplayName("provider 非 local 时 ensureRunning() 直接返回，不拉起进程")
    void ensureRunningSkipsForNonLocalProvider() {
        Config.set("whisper.provider", "mock");
        WhisperProcessManager.ensureRunning();
        assertEquals(-1L, WhisperProcessManager.pid(), "mock 模式不托管子进程");
    }
}
