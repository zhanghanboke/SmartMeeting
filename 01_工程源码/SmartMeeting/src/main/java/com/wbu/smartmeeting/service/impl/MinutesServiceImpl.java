package com.wbu.smartmeeting.service.impl;

import com.wbu.smartmeeting.app.AppEventBus;
import com.wbu.smartmeeting.dao.MeetingDao;
import com.wbu.smartmeeting.dao.MeetingEventDao;
import com.wbu.smartmeeting.dao.MeetingMemberDao;
import com.wbu.smartmeeting.dao.MinutesDao;
import com.wbu.smartmeeting.event.MinutesFailedEvent;
import com.wbu.smartmeeting.event.MinutesReadyEvent;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingEvent;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.model.TranscribeResult;
import com.wbu.smartmeeting.model.enums.EventType;
import com.wbu.smartmeeting.model.enums.MinutesStatus;
import com.wbu.smartmeeting.service.MinutesService;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.Config;
import com.wbu.smartmeeting.util.DateUtil;
import com.wbu.smartmeeting.util.ErrorCode;
import com.wbu.smartmeeting.util.FileUtil;
import com.wbu.smartmeeting.util.Validator;
import com.wbu.smartmeeting.whisper.WhisperClient;
import com.wbu.smartmeeting.whisper.WhisperClientFactory;
import com.wbu.smartmeeting.whisper.WhisperProcessManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 会议纪要服务实现（异步生成 + 重试 + 查询）。
 *
 * <p>后台执行链（02 §6.3）：
 * <ol>
 *   <li>t_minutes upsert {@code PENDING}，记 {@code MINUTES_START}；</li>
 *   <li>校验 {@code recording_path} 存在且 &gt; 50KB，否 → {@code FAILED("录制文件不可用，无法转写")}；</li>
 *   <li>ffmpeg 抽 16k 单声道 wav（等 120s，退出码非 0 → {@code FAILED("音频抽取失败")}）；</li>
 *   <li>Whisper 就绪（{@link WhisperProcessManager#ensureRunning()}）+ 转写；</li>
 *   <li>{@link MinutesGenerator} 组装文本 + {@link KeywordExtractor} 关键词 → 写 {@code minutes/meeting_{no}.txt}；</li>
 *   <li>upsert {@code DONE}（content/keywords/file_path/word_count/transcribe_ms/model）→
 *       发 {@link MinutesReadyEvent} + 记 {@code MINUTES_DONE}；异常 → {@code FAILED} + 记 {@code MINUTES_FAILED}。</li>
 * </ol>
 * 线程模型：单线程后台 Executor（守护线程 {@code minutes-worker}），<b>不占调用线程 / UI 线程</b>；
 * 同一会议用 {@code inFlight} 去重，重复调用返回同一个 Future。</p>
 */
public class MinutesServiceImpl implements MinutesService {

    private static final Logger LOG = AppLogger.getLogger(MinutesServiceImpl.class);

    /** 抽音频的最长等待秒数。 */
    private static final int FFMPEG_TIMEOUT_SECONDS = 120;

    /** 纪要查询关键字上限（字符 / 词数）。 */
    private static final int KEYWORD_MAX_LENGTH = Validator.KEYWORD_MAX_LENGTH;
    private static final int KEYWORD_MAX_WORDS = Validator.KEYWORD_MAX_WORDS;

    private static final String MSG_AUDIO_UNUSABLE = "录制文件不可用，无法转写";
    private static final String MSG_AUDIO_EXTRACT_FAILED = "音频抽取失败";
    private static final String MSG_NO_SPEECH = "未识别到有效语音内容";

    private final MeetingDao meetingDao;
    private final MeetingMemberDao memberDao;
    private final MinutesDao minutesDao;
    private final MeetingEventDao eventDao;

    /** 单线程后台执行器：保证同一时刻只跑一个重任务（CPU 转写），不抢 UI 线程。 */
    private final ExecutorService executor;

    /** 正在生成中的任务：meetingNo -> Future（并发去重）。 */
    private final Map<String, CompletableFuture<Minutes>> inFlight = new ConcurrentHashMap<>();

    /** 起始区的互斥锁：保证“检查有没有在跑 + 落 PENDING + 提交任务”是原子的。 */
    private final Object startLock = new Object();

    /**
     * 应用是否正在关闭：{@link #shutdown()} 先置 true 再 {@code shutdownNow()}。
     * 关闭导致的任务中断<b>不写 FAILED</b>（保留 PENDING，下次启动可重新生成），避免把“用户关窗口”误记成“转写失败”。
     */
    private volatile boolean shuttingDown = false;

    public MinutesServiceImpl(MeetingDao meetingDao, MeetingMemberDao memberDao, MinutesDao minutesDao,
                              MeetingEventDao eventDao) {
        this.meetingDao = meetingDao;
        this.memberDao = memberDao;
        this.minutesDao = minutesDao;
        this.eventDao = eventDao;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "minutes-worker");
            t.setDaemon(true);
            return t;
        });
    }

    // ------------------------------------------------------------ 生成

    @Override
    public CompletableFuture<Minutes> generateAsync(String meetingNo) {
        String no = Validator.trim(meetingNo);
        if (no.isEmpty()) {
            throw new BusinessException(ErrorCode.MEETING_NOT_FOUND, "会议号不存在，请检查后重试");
        }
        synchronized (startLock) {
            CompletableFuture<Minutes> running = inFlight.get(no);
            if (running != null) {
                LOG.info("该会议纪要正在生成中，复用已有任务：meetingNo=" + no);
                return running;
            }
            Meeting meeting = meetingDao.findByNo(no);
            if (meeting == null) {
                throw new BusinessException(ErrorCode.MEETING_NOT_FOUND, "会议号不存在，请检查后重试");
            }
            Minutes existing = minutesDao.findByMeetingNo(no);
            if (existing != null && existing.getStatus() == MinutesStatus.DONE) {
                LOG.info("纪要已生成且状态为 DONE，跳过重复生成（如需覆盖请用 retry）：meetingNo=" + no);
                return CompletableFuture.completedFuture(existing);
            }
            LocalDateTime now = DateUtil.now();
            Minutes minutes;
            if (existing == null) {
                minutes = new Minutes();
                minutes.setMeetingId(meeting.getId());
                minutes.setMeetingNo(no);
                minutes.setTitle(meeting.getTitle());
                minutes.setRetryCount(0);
                minutes.setCreateTime(now);
                minutes.setUpdateTime(now);
                minutes.setStatus(MinutesStatus.PENDING);
            } else {
                minutes = existing;
                minutes.setTitle(meeting.getTitle());
                minutes.setStatus(MinutesStatus.PENDING);
                minutes.setErrorMsg(null);
                minutes.setUpdateTime(now);
            }
            minutesDao.upsert(minutes);
            addEvent(meeting, EventType.MINUTES_START, null, "开始生成会议纪要（状态=PENDING）", now);
            LOG.info("提交纪要生成任务：meetingNo=" + no + "，title=" + meeting.getTitle());
            return submit(meeting, minutes);
        }
    }

    @Override
    public CompletableFuture<Minutes> retry(long minutesId, long operatorId) {
        return retry(minutesId, operatorId, true);
    }

    @Override
    public CompletableFuture<Minutes> retry(long minutesId, long operatorId, boolean force) {
        Minutes minutes = minutesDao.findById(minutesId);
        if (minutes == null) {
            throw new BusinessException(ErrorCode.MINUTES_NOT_FOUND, "会议纪要不存在");
        }
        Meeting meeting = meetingDao.findById(minutes.getMeetingId());
        if (meeting == null) {
            throw new BusinessException(ErrorCode.MEETING_NOT_FOUND, "会议号不存在，请检查后重试");
        }
        if (meeting.getHostUserId() == null || meeting.getHostUserId() != operatorId) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅会议主持人可执行该操作");
        }
        synchronized (startLock) {
            String no = meeting.getMeetingNo();
            CompletableFuture<Minutes> running = inFlight.get(no);
            if (running != null) {
                LOG.info("纪要正在生成中，忽略重复的重新生成请求：meetingNo=" + no);
                return running;
            }
            if (minutes.getStatus() == MinutesStatus.DONE && !force) {
                throw new BusinessException(ErrorCode.INVALID_PARAM, "该纪要已完成，重新生成将覆盖已有内容，请确认后再试");
            }
            LocalDateTime now = DateUtil.now();
            // 只重置状态与重试计数；content/keywords/file_path 保留 —— 重跑失败时旧内容不丢
            minutes.setRetryCount((minutes.getRetryCount() == null ? 0 : minutes.getRetryCount()) + 1);
            minutes.setStatus(MinutesStatus.PENDING);
            minutes.setErrorMsg(null);
            minutes.setTitle(meeting.getTitle());
            minutes.setUpdateTime(now);
            minutesDao.upsert(minutes);
            addEvent(meeting, EventType.MINUTES_START, operatorId,
                    "重新生成会议纪要（第 " + minutes.getRetryCount() + " 次）", now);
            LOG.info("提交纪要重新生成任务：meetingNo=" + no + "，retryCount=" + minutes.getRetryCount());
            return submit(meeting, minutes);
        }
    }

    /** 提交到后台单线程执行；同一 meetingNo 的 Future 存入 inFlight 去重。 */
    private CompletableFuture<Minutes> submit(Meeting meeting, Minutes minutes) {
        String no = meeting.getMeetingNo();
        CompletableFuture<Minutes> future = new CompletableFuture<>();
        inFlight.put(no, future);
        try {
            executor.execute(() -> {
                Minutes result;
                try {
                    result = runTask(meeting, minutes);
                } catch (Throwable t) {
                    // runTask 内部已兜底；这里是最后一道保险，保证 Future 一定完成
                    result = shuttingDown ? null : fail(no, meeting, reasonOf(t));
                }
                if (result == null) {
                    // 应用关闭被中断：回读库里当前状态（通常仍是 PENDING）返回，避免调用方拿 null
                    try {
                        result = minutesDao.findByMeetingNo(no);
                    } catch (RuntimeException ignored) {
                        // 回读失败就算了
                    }
                }
                inFlight.remove(no, future);
                future.complete(result);
            });
        } catch (RejectedExecutionException e) {
            inFlight.remove(no, future);
            LOG.log(Level.SEVERE, "纪要任务提交被拒绝（线程池已关闭）：meetingNo=" + no, e);
            throw new BusinessException(ErrorCode.DB_ERROR, "纪要任务队列已关闭，请重启应用后重试", e);
        }
        return future;
    }

    /** 后台任务主体：任何异常都转成 FAILED 落库并返回，不向外抛。 */
    private Minutes runTask(Meeting meeting, Minutes minutes) {
        String no = meeting.getMeetingNo();
        long started = System.currentTimeMillis();
        Path wav = null;
        try {
            LOG.info("开始生成纪要：meetingNo=" + no + "，标题=" + meeting.getTitle());

            // 1) 定位并校验录制文件（> 50KB 才认为有内容）
            String relPath = meeting.getRecordingPath();
            if (relPath == null || relPath.isBlank()) {
                relPath = "recordings/meeting_" + no + ".mp4";
            }
            Path mp4 = FileUtil.resolveSafe(relPath);
            long sourceSize = FileUtil.sizeOf(mp4);
            if (!Files.isRegularFile(mp4) || sourceSize < FileUtil.MIN_RECORDING_BYTES) {
                LOG.warning("录制文件不可用：path=" + mp4 + "，size=" + sourceSize + " 字节");
                throw new BusinessException(ErrorCode.IO_ERROR, MSG_AUDIO_UNUSABLE);
            }

            // 2) ffmpeg 抽 16k 单声道 16bit wav
            wav = extractAudio(meeting, mp4);

            // 3) 确保 Whisper 就绪后转写
            WhisperProcessManager.ensureRunning();
            WhisperClient client = WhisperClientFactory.create();
            String provider = Config.get("whisper.provider", "local");
            String language = Config.get("whisper.language", "zh");
            TranscribeResult result = client.transcribe(wav, language);
            if (result == null || result.text() == null || result.text().isBlank()) {
                throw new BusinessException(ErrorCode.TRANSCRIBE_FAILED, MSG_NO_SPEECH);
            }

            // 4) 组装纪要文本 + 关键词
            List<MeetingMember> members = memberDao.listByMeeting(meeting.getId());
            List<String> memberNames = memberDao.listMemberNames(meeting.getId());
            String transcript = MinutesGenerator.buildTranscript(result);
            String keywords = KeywordExtractor.extract(meeting.getTitle(), transcript, memberNames);
            String modelLabel = MinutesGenerator.describeModel(result.model(), provider, language);
            LocalDateTime generateTime = DateUtil.now();
            String body = MinutesGenerator.build(meeting, members, result, keywords, modelLabel, generateTime);

            // 5) 写 txt（UTF-8，覆盖写）
            String relFile = "minutes/meeting_" + no + ".txt";
            Path file = FileUtil.resolveSafe(relFile);
            FileUtil.writeString(file, body);

            // 6) 落库 DONE
            LocalDateTime now = DateUtil.now();
            Minutes latest = minutesDao.findByMeetingNo(no);
            Minutes target = latest != null ? latest : minutes;
            target.setTitle(meeting.getTitle());
            target.setContent(transcript);
            target.setKeywords(keywords);
            target.setFilePath(relFile);
            target.setWordCount(transcript.length());
            target.setTranscribeMs((int) Math.min(Integer.MAX_VALUE, result.elapsedMs()));
            target.setModel(truncate(result.model() == null || result.model().isBlank() ? provider : result.model(), 50));
            target.setStatus(MinutesStatus.DONE);
            target.setErrorMsg(null);
            target.setUpdateTime(now);
            if (target.getCreateTime() == null) {
                target.setCreateTime(now);
            }
            minutesDao.upsert(target);

            addEvent(meeting, EventType.MINUTES_DONE, null,
                    "纪要生成完成：字数=" + transcript.length() + "，转写耗时=" + result.elapsedMs() + "ms，模型="
                            + target.getModel() + "，文件=" + relFile, now);
            AppEventBus.getInstance().publish(new MinutesReadyEvent(no));
            LOG.info("纪要生成完成：meetingNo=" + no + "，字数=" + transcript.length() + "，转写耗时="
                    + result.elapsedMs() + "ms，总耗时=" + (System.currentTimeMillis() - started) + "ms");
            return target;
        } catch (Throwable t) {
            if (shuttingDown) {
                // 应用退出打断（executor.shutdownNow 的 interrupt / ffmpeg 被杀）：不写 FAILED、不动旧内容，保留 PENDING
                LOG.info("应用关闭，纪要任务中断，保留 PENDING 待下次重新生成：meetingNo=" + no);
                return null;
            }
            String reason = reasonOf(t);
            LOG.log(Level.WARNING, "纪要生成失败：meetingNo=" + no + " -> " + reason, t);
            return fail(no, meeting, reason);
        } finally {
            // 语音文件持久化保留（recordings/meeting_{会议号}.wav），不再删除
            if (wav != null) {
                LOG.fine("语音文件保留：" + wav.getFileName());
            }
        }
    }

    /** 用 ffmpeg 从 mp4 抽 16k 单声道 wav（等 120s，超时强杀）并持久化到 recordings/meeting_{会议号}.wav（语音文件）。失败抛 BusinessException("音频抽取失败")。 */
    private Path extractAudio(Meeting meeting, Path mp4) {
        String ffmpeg = Config.get("ffmpeg.path", "ffmpeg");
        // 语音文件：与录制 mp4 同目录持久化（可独立回放 / 重新转写；由 ffmpeg 生成）
        Path wav = FileUtil.recordingsDir().resolve("meeting_" + meeting.getMeetingNo() + ".wav");
        List<String> command = List.of(ffmpeg, "-y", "-hide_banner", "-loglevel", "error",
                "-i", mp4.toString(), "-vn", "-ac", "1", "-ar", "16000", "-c:a", "pcm_s16le", wav.toString());
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(FileUtil.storageRoot().toFile());
        pb.redirectErrorStream(true);

        StringBuffer output = new StringBuffer();
        Process process = null;
        try {
            process = pb.start();
            Thread drain = drainAsync(process, output);
            boolean finished = process.waitFor(FFMPEG_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                LOG.warning("ffmpeg 抽音频超时（" + FFMPEG_TIMEOUT_SECONDS + "s），已强制结束：meetingNo=" + meeting.getMeetingNo());
                throw new BusinessException(ErrorCode.IO_ERROR, MSG_AUDIO_EXTRACT_FAILED);
            }
            int exit = process.exitValue();
            drain.join(1000L);
            if (exit != 0) {
                LOG.warning("ffmpeg 抽音频失败（exit=" + exit + "）：" + abbreviate(output, 500));
                throw new BusinessException(ErrorCode.IO_ERROR, MSG_AUDIO_EXTRACT_FAILED);
            }
            long wavSize = FileUtil.sizeOf(wav);
            if (wavSize <= 0) {
                LOG.warning("ffmpeg 退出码为 0 但 wav 为空：" + wav);
                throw new BusinessException(ErrorCode.IO_ERROR, MSG_AUDIO_EXTRACT_FAILED);
            }
            LOG.info("ffmpeg 抽音频完成：" + wav.getFileName() + "（" + wavSize + " 字节）");
            return wav;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "启动 ffmpeg 失败（请检查 ffmpeg.path 配置）：" + e.getMessage(), e);
            throw new BusinessException(ErrorCode.IO_ERROR, MSG_AUDIO_EXTRACT_FAILED, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) {
                process.destroyForcibly();
            }
            throw new BusinessException(ErrorCode.IO_ERROR, MSG_AUDIO_EXTRACT_FAILED, e);
        }
    }

    private Thread drainAsync(Process process, StringBuffer sink) {
        Thread t = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (sink.length() < 4000) {
                        sink.append(line).append('\n');
                    }
                }
            } catch (IOException ignored) {
                // 进程结束后流关闭属正常
            }
        }, "minutes-ffmpeg-drain");
        t.setDaemon(true);
        t.start();
        return t;
    }

    /** 置 FAILED + error_msg + 事件 + 事件总线通知；任何异常只记日志。 */
    private Minutes fail(String meetingNo, Meeting meeting, String reason) {
        LocalDateTime now = DateUtil.now();
        Minutes target = null;
        try {
            target = minutesDao.findByMeetingNo(meetingNo);
            if (target == null) {
                target = new Minutes();
                target.setMeetingId(meeting.getId());
                target.setMeetingNo(meetingNo);
                target.setTitle(meeting.getTitle());
                target.setRetryCount(0);
                target.setCreateTime(now);
            }
            target.setStatus(MinutesStatus.FAILED);
            target.setErrorMsg(truncate(reason, 255));
            target.setUpdateTime(now);
            minutesDao.upsert(target);
            addEvent(meeting, EventType.MINUTES_FAILED, null, "纪要生成失败：" + reason, now);
            AppEventBus.getInstance().publish(new MinutesFailedEvent(meetingNo, truncate(reason, 255)));
            LOG.warning("纪要状态已置为 FAILED：meetingNo=" + meetingNo + "，原因=" + reason);
        } catch (Throwable t) {
            LOG.log(Level.SEVERE, "写入纪要失败状态时再次出错：meetingNo=" + meetingNo + " -> " + t.getMessage(), t);
        }
        return target;
    }

    /** 把任意异常翻译成可直接展示的中文原因（01 §3.5 归类文案）。 */
    private String reasonOf(Throwable t) {
        if (t instanceof BusinessException be) {
            return be.getMessage();
        }
        if (t instanceof HttpTimeoutException) {
            return "转写超时，请稍后重试";
        }
        String msg = t.getMessage();
        return "纪要生成失败：" + (msg == null || msg.isBlank() ? t.getClass().getSimpleName() : msg);
    }

    // ------------------------------------------------------------ 查询

    @Override
    public List<Minutes> listRecent(long userId, int limit) {
        int n = Math.max(1, Math.min(50, limit));
        // 复用 search 的 SQL（EXISTS 数据隔离 + status='DONE' + create_time DESC LIMIT 50），这里只截取前 n 条
        List<Minutes> all = minutesDao.search(userId, List.of());
        List<Minutes> result = all.size() <= n ? all : new ArrayList<>(all.subList(0, n));
        LOG.info("纪要最近列表：userId=" + userId + "，返回 " + result.size() + " 条（上限 " + n + "）");
        return result;
    }

    @Override
    public List<Minutes> search(long userId, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "请输入查询关键字");
        }
        String kw = keyword.trim();
        if (kw.length() > KEYWORD_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "关键字不能超过 30 个字符");
        }
        String[] parts = kw.split("\\s+");
        List<String> words = new ArrayList<>();
        for (String part : parts) {
            if (part != null && !part.isEmpty()) {
                words.add(part);
            }
        }
        if (words.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "请输入查询关键字");
        }
        if (words.size() > KEYWORD_MAX_WORDS) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "关键字最多 5 个");
        }
        List<String> patterns = new ArrayList<>(words.size());
        for (String word : words) {
            patterns.add("%" + escapeLike(word) + "%");
        }
        List<Minutes> result = minutesDao.search(userId, patterns);
        LOG.info("纪要查询：userId=" + userId + "，关键字=[" + kw + "]，命中 " + result.size() + " 条");
        return result;
    }

    /** LIKE 转义：{@code \ % _} 视为普通字符（SQL 侧配 {@code ESCAPE '\'}）。 */
    static String escapeLike(String word) {
        StringBuilder sb = new StringBuilder(word.length() + 8);
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c == '\\' || c == '%' || c == '_') {
                sb.append('\\');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    @Override
    public Minutes findByMeetingNo(String meetingNo) {
        return meetingNo == null || meetingNo.isBlank() ? null : minutesDao.findByMeetingNo(meetingNo.trim());
    }

    @Override
    public Minutes findById(long minutesId) {
        return minutesDao.findById(minutesId);
    }

    @Override
    public Minutes findByMeetingId(long meetingId) {
        return minutesDao.findByMeetingId(meetingId);
    }

    @Override
    public String readContentFile(Minutes minutes) {
        if (minutes == null) {
            throw new BusinessException(ErrorCode.MINUTES_NOT_FOUND, "会议纪要不存在");
        }
        String rel = minutes.getFilePath();
        if (rel == null || rel.isBlank()) {
            return fallbackToContent(minutes);
        }
        Path file = FileUtil.resolveSafe(rel);
        if (!Files.isRegularFile(file)) {
            LOG.warning("纪要文件缺失，尝试用库中正文兜底：" + file);
            return fallbackToContent(minutes);
        }
        return FileUtil.readString(file);
    }

    private String fallbackToContent(Minutes minutes) {
        String content = minutes.getContent();
        if (content != null && !content.isBlank()) {
            return content;
        }
        throw new BusinessException(ErrorCode.IO_ERROR, "纪要文件不存在，无法读取");
    }

    @Override
    public boolean isGenerating(String meetingNo) {
        return meetingNo != null && inFlight.containsKey(meetingNo.trim());
    }

    @Override
    public void shutdown() {
        shuttingDown = true;
        executor.shutdownNow();
        inFlight.clear();
        LOG.info("纪要后台线程池已关闭");
    }

    // ------------------------------------------------------------ 内部辅助

    private void addEvent(Meeting meeting, EventType type, Long userId, String detail, LocalDateTime time) {
        try {
            eventDao.insert(new MeetingEvent(meeting.getId(), meeting.getMeetingNo(), type, userId, detail, time));
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "写会议事件失败（已忽略）：" + type + " -> " + e.getMessage(), e);
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String abbreviate(CharSequence s, int max) {
        if (s == null) {
            return "";
        }
        String one = s.toString().replace('\n', ' ').replace('\r', ' ').trim();
        return one.length() <= max ? one : one.substring(0, max) + "…";
    }
}
