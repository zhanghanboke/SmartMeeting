package com.wbu.smartmeeting.whisper;

import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.Config;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.FileUtil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 本地 Whisper 服务进程管理器（02_系统架构设计.md §6.2 / 裁决 A17）。
 *
 * <p>{@link #ensureRunning()} 逻辑：
 * <ol>
 *   <li>{@code /health} 通（1s 超时）→ 直接返回，<b>不重复拉起</b>（含人工用 bat 起的服务）；</li>
 *   <li>不通且 {@code whisper.autoStart=true} → {@code ProcessBuilder(pythonExe, script)}（解释器见 {@link #resolvePythonExe()}：
 *       环境变量 {@code WHISPER_PYTHON} &gt; 配置路径 &gt; 自动探测 {@code tools/whisper/.venv} &gt; {@code python}），
 *       工作目录=工程根，注入 {@code HF_ENDPOINT / WHISPER_MODEL / WHISPER_DEVICE / WHISPER_COMPUTE / WHISPER_PORT / WHISPER_MODELS_DIR}；</li>
 *   <li>每 2s 轮询 {@code /health}，最长 120s（CPU 载模型 10~40s）；超时抛
 *       {@code BusinessException(WHISPER_UNAVAILABLE, "无法连接转写服务，请确认本地 Whisper 服务已启动")}；</li>
 *   <li>{@link AtomicBoolean} 防重入（并发调用只拉起一次）；进程输出抽到守护线程写日志；JVM 退出时销毁。</li>
 * </ol>
 */
public final class WhisperProcessManager {

    private static final Logger LOG = AppLogger.getLogger("whisper");

    /** 健康轮询间隔（毫秒）。 */
    private static final long POLL_INTERVAL_MS = 2000L;
    /** 启动等待上限（秒）。 */
    private static final int START_TIMEOUT_SECONDS = 120;

    private static final String MSG_UNAVAILABLE = "无法连接转写服务，请确认本地 Whisper 服务已启动";

    private static final AtomicBoolean STARTING = new AtomicBoolean(false);
    private static final Object LOCK = new Object();

    private static volatile Process process;
    private static volatile boolean hookRegistered = false;

    private WhisperProcessManager() {
    }

    /** 懒启动：已健康则直接返回；否则按配置拉起本地服务并等待就绪。 */
    public static void ensureRunning() {
        String provider = Config.get("whisper.provider", "local").trim().toLowerCase();
        if (!"local".equals(provider)) {
            // mock / openai 模式无需本地进程；连通性由客户端自己负责
            return;
        }
        if (health()) {
            return;
        }
        if (!Config.getBool("whisper.autoStart", true)) {
            LOG.warning("本地 Whisper 服务未运行，且 whisper.autoStart=false，不自动拉起");
            throw new BusinessException(ErrorCode.WHISPER_UNAVAILABLE, MSG_UNAVAILABLE);
        }
        if (!STARTING.compareAndSet(false, true)) {
            // 另一个线程/调用正在拉起：等它就绪即可
            LOG.info("Whisper 服务正在启动中，等待就绪……");
            if (waitHealthy(START_TIMEOUT_SECONDS)) {
                return;
            }
            throw new BusinessException(ErrorCode.WHISPER_UNAVAILABLE, MSG_UNAVAILABLE);
        }
        try {
            if (health()) {
                return;
            }
            startProcess();
            if (!waitHealthy(START_TIMEOUT_SECONDS)) {
                LOG.warning("等待 Whisper 服务就绪超时（" + START_TIMEOUT_SECONDS + "s），请查看 logs/whisper_proc.log 与日志输出");
                throw new BusinessException(ErrorCode.WHISPER_UNAVAILABLE, MSG_UNAVAILABLE);
            }
            LOG.info("本地 Whisper 服务已就绪：" + healthUrl());
        } finally {
            STARTING.set(false);
        }
    }

    private static void startProcess() {
        String pythonExe = resolvePythonExe();
        String script = Config.get("whisper.script", "tools/whisper/whisper_server.py");
        Path root = FileUtil.storageRoot();

        Path scriptPath = FileUtil.resolveSafe(root, script);
        if (!Files.isRegularFile(scriptPath)) {
            LOG.warning("未找到 Whisper 启动脚本：" + scriptPath);
            throw new BusinessException(ErrorCode.WHISPER_UNAVAILABLE, MSG_UNAVAILABLE);
        }

        ProcessBuilder pb = new ProcessBuilder(pythonExe, scriptPath.toString());
        pb.directory(root.toFile());
        pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.put("HF_ENDPOINT", "https://hf-mirror.com");
        env.put("WHISPER_MODEL", Config.get("whisper.model", "small"));
        env.put("WHISPER_DEVICE", Config.get("whisper.device", "cpu"));
        env.put("WHISPER_COMPUTE", Config.get("whisper.compute", "int8"));
        env.put("WHISPER_PORT", String.valueOf(resolvePort()));
        env.put("WHISPER_MODELS_DIR", Config.get("whisper.modelsDir", "tools/whisper/models"));
        env.put("PYTHONIOENCODING", "utf-8");

        try {
            synchronized (LOCK) {
                if (process != null && process.isAlive()) {
                    return;
                }
                process = pb.start();
                registerShutdownHook();
            }
            long pid = process.pid();
            LOG.info("已拉起本地 Whisper 服务进程：pid=" + pid + "，命令=" + pb.command());
            startLogPump(process);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "启动本地 Whisper 服务失败：" + e.getMessage(), e);
            throw new BusinessException(ErrorCode.WHISPER_UNAVAILABLE, MSG_UNAVAILABLE, e);
        }
    }

    /**
     * 解析用哪个 Python 解释器拉起本地 Whisper 服务（优先级从高到低）：
     * <ol>
     *   <li>环境变量 {@code WHISPER_PYTHON}（显式指定，最高优先）；</li>
     *   <li>{@code whisper.pythonExe} 配了路径（含相对工程根或绝对路径）且文件存在 → 用该路径；</li>
     *   <li>配置留空或只写了裸命令（{@code python}/{@code python3}）→ <b>自动探测工程内虚拟环境</b>
     *       {@code tools/whisper/.venv/Scripts/python.exe}（Windows）/ {@code tools/whisper/.venv/bin/python}（POSIX），
     *       存在则优先（依赖 faster-whisper 装在这个 venv 里，系统 python 往往没有）；</li>
     *   <li>以上都不成立 → 回落到配置值（默认 {@code python}）。</li>
     * </ol>
     */
    static String resolvePythonExe() {
        String env = System.getenv("WHISPER_PYTHON");
        if (env != null && !env.isBlank()) {
            LOG.info("使用环境变量 WHISPER_PYTHON 指定的解释器：" + env.trim());
            return env.trim();
        }
        Path root = FileUtil.storageRoot();
        String configured = Config.get("whisper.pythonExe", "python").trim();

        if (!configured.isEmpty() && !isBareCommand(configured)) {
            // 配了路径：先按相对工程根解析，再按绝对路径
            try {
                Path relative = FileUtil.resolveSafe(root, configured);
                if (Files.isRegularFile(relative)) {
                    LOG.info("使用配置的解释器：" + relative);
                    return relative.toString();
                }
            } catch (RuntimeException ignored) {
                // 不是合法相对路径，继续尝试绝对路径
            }
            try {
                Path absolute = Path.of(configured);
                if (Files.isRegularFile(absolute)) {
                    LOG.info("使用配置的解释器：" + absolute);
                    return absolute.toString();
                }
            } catch (RuntimeException ignored) {
                // 非法路径，落到自动探测
            }
            LOG.warning("配置的 whisper.pythonExe 不存在：" + configured + "，尝试自动探测工程内虚拟环境");
        }

        Path[] candidates = new Path[]{
                root.resolve("tools/whisper/.venv/Scripts/python.exe"),
                root.resolve("tools/whisper/.venv/bin/python")};
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                LOG.info("自动探测到工程内虚拟环境解释器：" + candidate);
                return candidate.toString();
            }
        }
        String fallback = configured.isEmpty() ? "python" : configured;
        LOG.info("未找到工程内虚拟环境，使用 PATH 中的解释器：" + fallback);
        return fallback;
    }

    /** 是否只是裸命令名（不含路径分隔符/盘符）。 */
    private static boolean isBareCommand(String command) {
        return command.indexOf('/') < 0 && command.indexOf('\\') < 0 && command.indexOf(':') < 0;
    }

    /** 进程输出重定向到日志线程（不阻塞、不吞）。 */
    private static void startLogPump(Process proc) {
        Thread t = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    LOG.info("[whisper-proc] " + line);
                }
            } catch (IOException e) {
                LOG.log(Level.FINE, "Whisper 进程输出流已关闭：" + e.getMessage());
            }
        }, "whisper-proc-log");
        t.setDaemon(true);
        t.start();
    }

    /** 轮询健康检查，最长 {@code timeoutSeconds} 秒。 */
    private static boolean waitHealthy(int timeoutSeconds) {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            if (health()) {
                return true;
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return health();
    }

    /**
     * {@code /health} 探测：1s 超时，任何异常都视为不健康（不抛）。
     *
     * <p>判据与本地服务契约一致：HTTP 200 <b>且</b> {@code loaded=true}（服务启动后会先返回
     * {@code {"status":"ok","loaded":false}} 再在模型载入完成后转 true；只看 200 会误判为“已就绪”）。
     * 若响应体里没有 {@code loaded} 字段（例如换成通用 HTTP 健康端点），则按 200 即健康处理。</p>
     */
    public static boolean health() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(800)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(healthUrl()))
                    .timeout(Duration.ofSeconds(1))
                    .GET()
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                return false;
            }
            String body = resp.body() == null ? "" : resp.body().replace(" ", "");
            if (body.contains("\"loaded\"")) {
                return body.contains("\"loaded\":true");
            }
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 健康检查地址（由 {@code whisper.baseUrl} 推导）。 */
    public static String healthUrl() {
        String base = Config.get("whisper.baseUrl", "http://127.0.0.1:8790").trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.endsWith("/v1")) {
            base = base.substring(0, base.length() - 3);
        }
        return base + "/health";
    }

    /** 从 {@code whisper.baseUrl} 解析端口（解析失败用 8790）。 */
    public static int resolvePort() {
        try {
            String base = Config.get("whisper.baseUrl", "http://127.0.0.1:8790").trim();
            URI uri = URI.create(base);
            int port = uri.getPort();
            if (port > 0) {
                return port;
            }
        } catch (RuntimeException ignored) {
            // 落到默认端口
        }
        return 8790;
    }

    /** 停止本地服务进程（幂等；JVM 退出时自动调用）。 */
    public static void shutdown() {
        Process proc;
        synchronized (LOCK) {
            proc = process;
            process = null;
        }
        if (proc == null) {
            return;
        }
        try {
            if (proc.isAlive()) {
                proc.destroy();
                if (!proc.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    proc.destroyForcibly();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            proc.destroyForcibly();
        } catch (Exception e) {
            LOG.log(Level.FINE, "停止 Whisper 进程时出现异常：" + e.getMessage());
        }
    }

    /** 注册 JVM 退出钩子（只注册一次）。 */
    private static void registerShutdownHook() {
        synchronized (LOCK) {
            if (hookRegistered) {
                return;
            }
            Runtime.getRuntime().addShutdownHook(new Thread(WhisperProcessManager::shutdown, "whisper-shutdown"));
            hookRegistered = true;
        }
    }

    /** 语义化别名：JVM 退出前销毁子进程（等价于 {@link #shutdown()}）。 */
    public static void destroyOnExit() {
        shutdown();
    }

    /** 当前托管的进程 pid（未启动返回 -1）。 */
    public static long pid() {
        Process p = process;
        return p != null && p.isAlive() ? p.pid() : -1L;
    }
}
