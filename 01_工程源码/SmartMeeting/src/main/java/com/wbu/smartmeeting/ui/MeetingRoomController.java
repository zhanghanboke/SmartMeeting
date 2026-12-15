package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.AppEventBus;
import com.wbu.smartmeeting.app.MediaServerBootstrap;
import com.wbu.smartmeeting.event.MeetingChangedEvent;
import com.wbu.smartmeeting.event.MinutesFailedEvent;
import com.wbu.smartmeeting.event.MinutesReadyEvent;
import com.wbu.smartmeeting.media.MediaState;
import com.wbu.smartmeeting.media.capture.CaptureManager;
import com.wbu.smartmeeting.media.capture.DeviceDetector;
import com.wbu.smartmeeting.media.capture.MediaDeviceInfo;
import com.wbu.smartmeeting.media.client.AudioFrame;
import com.wbu.smartmeeting.media.client.MediaClient;
import com.wbu.smartmeeting.media.client.MediaListener;
import com.wbu.smartmeeting.media.client.MemberView;
import com.wbu.smartmeeting.media.client.VideoFrame;
import com.wbu.smartmeeting.media.record.RecordingResult;
import com.wbu.smartmeeting.media.record.RecordingService;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.MinutesStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;
import com.wbu.smartmeeting.service.MeetingService;
import com.wbu.smartmeeting.service.MinutesService;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.FxUtil;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 会议室控制器（MVC 的 Controller）：组合 {@link MediaClient}（信令/UDP/音频播放）+ {@link CaptureManager}（三路采集）
 * + {@link RecordingService}（主持人端录制）+ MeetingService / MinutesService / AppEventBus，把结果翻成 {@link MeetingRoomView} 的更新。
 *
 * <p>关键流程：
 * <ul>
 *   <li>进入：读会议 → 判定主持人 →（参会者）joinByNo 写成员 → 连媒体服务 → 主持人 createRoom / 参会者 joinRoom →
 *       设备探测 → 主持人默认 摄像头+麦克风 开、屏幕共享关；参会者默认全关。</li>
 *   <li>开始（仅主持人）：至少开摄像头或屏幕共享 → DB start（SCHEDULED→ONGOING）→ 信令 START → 自动开始录制 → 录制计时。</li>
 *   <li>结束（仅主持人）：停止录制并落盘（后台线程，最长约 13s）→ markRecording(SAVED/FAILED) → DB end →
 *       信令 END → 停采集 → 录制有效则触发 {@code MinutesService.generateAsync}。</li>
 *   <li>纪要状态：订阅 MinutesReadyEvent / MinutesFailedEvent，并按 {@code isGenerating} 刷新状态条。</li>
 * </ul>
 * 所有 {@link MediaListener} 回调都在后台线程 → 本类统一切回 JavaFX 线程再动控件。</p>
 */
public final class MeetingRoomController implements MediaListener {

    private static final Logger LOG = AppLogger.getLogger(MeetingRoomController.class);

    private static final String MSG_HOST_ONLY = "仅会议主持人可执行该操作";

    private final MeetingRoomView view;
    private final MainView main;
    private final String meetingNo;
    private final User user;
    private final long userId;

    private volatile Meeting meeting;
    private volatile Minutes minutes;
    private volatile String hostName = "—";
    private volatile boolean isHost;
    private volatile boolean ended;
    private volatile boolean closed;
    private volatile boolean loaded;
    private volatile boolean busy;

    private volatile MediaClient client;
    private volatile CaptureManager captureManager;
    private volatile RecordingService recordingService;
    private volatile MediaDeviceInfo deviceInfo = MediaDeviceInfo.empty();
    private volatile MediaState localDesired = new MediaState(false, false, false);

    private Timeline ticker;
    private volatile LocalDateTime timerBase;

    // 视频帧合并：后台线程只存最新帧，FX 线程按需解码（避免 runLater 队列堆积）
    private final AtomicReference<VideoFrame> pendingScreen = new AtomicReference<>();
    private final AtomicReference<VideoFrame> pendingCamera = new AtomicReference<>();
    private final AtomicBoolean drainScheduled = new AtomicBoolean(false);
    private final AtomicBoolean signalAlerted = new AtomicBoolean(false);

    private final Consumer<MeetingChangedEvent> meetingChangedHandler;
    private final Consumer<MinutesReadyEvent> minutesReadyHandler;
    private final Consumer<MinutesFailedEvent> minutesFailedHandler;

    public MeetingRoomController(MeetingRoomView view, MainView main, String meetingNo) {
        this.view = view;
        this.main = main;
        this.meetingNo = meetingNo == null ? "" : meetingNo;
        User u = SessionContext.get().getUser();
        this.user = u;
        this.userId = u == null ? 0L : u.getIdValue();
        // 事件订阅（meetingNo 确定后再建立 lambda）
        this.meetingChangedHandler = e -> {
            if (e != null && this.meetingNo.equals(e.meetingNo()) && !closed) {
                refreshMeetingAsync();
            }
        };
        this.minutesReadyHandler = e -> {
            if (e != null && this.meetingNo.equals(e.meetingNo()) && !closed) {
                onMinutesReady();
            }
        };
        this.minutesFailedHandler = e -> {
            if (e != null && this.meetingNo.equals(e.meetingNo()) && !closed) {
                onMinutesFailed(e.errorMsg());
            }
        };
        // 本机设备选择回调（会议室右侧「本机设备」）
        view.setOnCameraDeviceChanged(this::switchCameraDevice);
        view.setOnMicDeviceChanged(this::switchMicDevice);
        view.setOnRefreshDevices(this::refreshDevices);
        view.setOnDurationChanged(this::onDurationChanged);
    }

    // ============================================================ 生命周期

    /** 启动会话（View 已显示在窗口后调用）。 */
    public void start() {
        AppEventBus.getInstance().subscribe(MeetingChangedEvent.class, meetingChangedHandler);
        AppEventBus.getInstance().subscribe(MinutesReadyEvent.class, minutesReadyHandler);
        AppEventBus.getInstance().subscribe(MinutesFailedEvent.class, minutesFailedHandler);

        if (user == null) {
            view.setHint("登录状态已失效，请重新登录后进入会议室", true);
            FxUtil.errorAlert("登录状态已失效，请重新登录");
            return;
        }
        view.setHint("正在进入会议室…", false);
        UiCommon.runAsync("进入会议室", this::loadAndJoin, this::afterInitial, err -> {
            if (closed) {
                return;
            }
            view.setHint("进入会议室失败：" + UiCommon.errorText(err), true);
            UiCommon.showError(err);
        });
    }

    /** 后台：读会议 + 连媒体服务 + 入会 + 设备探测；已结束的会议只读，不连媒体服务。 */
    private InitialResult loadAndJoin() {
        MeetingService ms = AppContext.getInstance().getMeetingService();
        Meeting m = ms.findByNo(meetingNo);
        boolean host = m.getHostUserId() != null && m.getHostUserId() == userId;
        this.meeting = m;
        this.isHost = host;
        this.hostName = resolveHostName(m, host);

        if (m.getStatus() == MeetingStatus.ENDED) {
            this.ended = true;
            this.minutes = AppContext.getInstance().getMinutesService().findByMeetingNo(meetingNo);
            return new InitialResult(m, host, "该会议已结束（只读）：可查看纪要状态与全文；主持人可重新生成纪要。");
        }

        if (!host) {
            // 参会者：写参会记录（幂等，不重复建行）；已结束会在 joinByNo 内被拒
            m = ms.joinByNo(meetingNo, userId);
            this.meeting = m;
        }

        MediaServerBootstrap.Info info = MediaServerBootstrap.current();
        MediaClient c = new MediaClient();
        c.addListener(this);
        c.connect(info.host(), info.tcpPort(), info.udpPort());
        this.client = c;
        if (host) {
            c.authenticate(userId, user.getMemberName());
            c.createRoom(meetingNo, m.getTitle());
        } else {
            c.joinRoom(meetingNo, userId, user.getMemberName());
        }
        LOG.info("已入会：meetingNo=" + meetingNo + ", host=" + host + ", memberId=" + c.memberId() + ", roomId=" + c.roomId());

        // 设备探测（约 1s）+ 采集管家
        MediaDeviceInfo di = DeviceDetector.detect();
        this.deviceInfo = di;
        CaptureManager cm = new CaptureManager(c);
        cm.setDeviceInfo(di);
        cm.setErrorListener(msg -> FxUtil.runLater(() -> handleCaptureNotice(msg)));
        this.captureManager = cm;
        if (host) {
            // 主持人默认：摄像头开、麦克风开、屏幕共享关（01 §3.4）
            MediaState desired = new MediaState(false, di.cameraUsable(), di.micUsable());
            this.localDesired = desired;
            cm.updateState(desired);
        } else {
            // 参会者默认全关（单机双实例避免抢设备）
            this.localDesired = new MediaState(false, false, false);
        }
        this.minutes = AppContext.getInstance().getMinutesService().findByMeetingNo(meetingNo);
        return new InitialResult(m, host, host
                ? "主持人视图：开始会议后自动录制；屏幕共享默认关闭，可按需勾选。"
                : "");
    }

    /** FX：入会后初始化界面状态。 */
    private void afterInitial(InitialResult r) {
        if (closed || r == null || r.meeting() == null) {
            return;
        }
        loaded = true;
        Meeting m = r.meeting();
        this.meeting = m;
        this.isHost = r.host();
        view.setMeetingTitle(m.getTitle());
        view.setRole(isHost);
        view.setHostName(this.hostName);
        view.setStatus(m.getStatus() == null ? MeetingStatus.SCHEDULED : m.getStatus());
        applyDeviceOptions(this.deviceInfo);
        applyDurationOptions();

        if (m.getStatus() == MeetingStatus.ENDED) {
            ended = true;
            view.setReadOnlyEnded();
            view.setHint(r.hint() == null ? "" : r.hint(), false);
            fillMembersFromDb();
            applyMinutes(new MinutesSnapshot(this.minutes, false));
            refreshMinutesAsync();
            return;
        }

        if (captureManager != null) {
            MediaState st = captureManager.state();
            view.setLocalMedia(st.isScreen(), st.isCamera(), st.isMic());
            localDesired = st.copy();
        } else {
            view.setLocalMedia(false, false, false);
        }
        if (client != null) {
            view.setMembers(client.members());
        }
        view.setHint(r.hint() == null ? "" : r.hint(), false);
        if (m.getStatus() == MeetingStatus.ONGOING) {
            timerBase = m.getActualStartTime() != null ? m.getActualStartTime() : LocalDateTime.now();
            startTicker();
        } else {
            view.setRecording(false, null);
        }
        updatePlaceholders();
        applyMinutes(new MinutesSnapshot(this.minutes, false));
        refreshMinutesAsync();
    }

    // ============================================================ 交互动作（由 View 调用）

    /** 设备复选框切换：仅主持人可开屏幕共享；后台启停采集后回读真实状态。 */
    public void onToggleMedia(boolean screen, boolean camera, boolean mic) {
        if (closed || !loaded) {
            return;
        }
        if (screen && !isHost) {
            // 非主持人：回弹为未勾选并提示固定文案
            MediaState cur = captureManager != null ? captureManager.state() : localDesired;
            view.setLocalMedia(cur.isScreen(), camera, mic);
            FxUtil.errorAlert("仅主持人可共享屏幕");
            return;
        }
        if (isEnded()) {
            view.setLocalMedia(localDesired.isScreen(), localDesired.isCamera(), localDesired.isMic());
            return;
        }
        final MediaState want = new MediaState(screen, camera, mic);
        this.localDesired = want;
        CaptureManager cm = this.captureManager;
        if (cm == null) {
            updatePlaceholders();
            return;
        }
        UiCommon.runAsync("切换设备", () -> {
            cm.updateState(want);
            return cm.state();
        }, actual -> {
            if (closed) {
                return;
            }
            this.localDesired = actual.copy();
            view.setLocalMedia(actual.isScreen(), actual.isCamera(), actual.isMic());
            updatePlaceholders();
        }, err -> {
            if (closed) {
                return;
            }
            view.setLocalMedia(localDesired.isScreen(), localDesired.isCamera(), localDesired.isMic());
            UiCommon.showError(err);
        });
    }

    /** 开始会议（仅主持人）：前置校验 → DB start → 信令 START → 自动录制。 */
    public void onStart() {
        if (closed || busy) {
            return;
        }
        if (!isHost) {
            FxUtil.errorAlert(MSG_HOST_ONLY);
            return;
        }
        Meeting m = this.meeting;
        if (m == null) {
            return;
        }
        if (m.getStatus() != MeetingStatus.SCHEDULED) {
            FxUtil.infoAlert("提示", "当前会议状态不允许开始会议（" + UiCommon.statusLabel(m.getStatus()) + "）");
            return;
        }
        MediaState st = captureManager != null ? captureManager.state()
                : new MediaState(view.isScreenChecked(), view.isCameraChecked(), view.isMicChecked());
        if (!st.isCamera() && !st.isScreen()) {
            // TC-17①：摄像头与屏幕共享至少开一个
            FxUtil.infoAlert("无法开始会议", "请至少开启摄像头或屏幕共享后再开始会议");
            return;
        }
        setBusy(true);
        view.setStartButtonText("正在开始…");
        final boolean cam = st.isCamera();
        final boolean mic = st.isMic();
        UiCommon.runAsync("开始会议", () -> {
            MeetingService ms = AppContext.getInstance().getMeetingService();
            Meeting started = ms.start(meetingNo, userId);
            this.meeting = started;
            try {
                if (client != null) {
                    client.startMeeting(meetingNo);
                }
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "媒体信令 START 失败（界面按数据库状态继续）：" + e.getMessage());
            }
            // 主持人开始会议即自动录制（无需再点「开始录制」）
            RecordingService rs = new RecordingService();
            RecordingResult rr = rs.start(meetingNo, cam, mic, deviceInfo.cameraName(), deviceInfo.micName());
            boolean recOk = rr != null && rr.ok();
            if (recOk) {
                this.recordingService = rs;
                ms.markRecording(meetingNo, RecordingStatus.RECORDING, rr.relativePath(), 0L, -1);
            } else {
                String why = rr == null ? "录制进程启动失败" : rr.message();
                LOG.warning("录制启动失败：" + why);
                ms.markRecording(meetingNo, RecordingStatus.FAILED, RecordingService.relativePathOf(meetingNo), 0L, -1);
            }
            return new StartOutcome(started, recOk, rr == null ? "录制进程启动失败" : rr.message());
        }, out -> {
            setBusy(false);
            view.setStartButtonText("开始会议");
            if (closed) {
                return;
            }
            this.meeting = out.meeting();
            this.ended = false;
            timerBase = out.meeting().getActualStartTime() != null ? out.meeting().getActualStartTime() : LocalDateTime.now();
            view.setStatus(MeetingStatus.ONGOING);
            startTicker();
            updatePlaceholders();
            if (!out.recordingOk()) {
                FxUtil.errorAlert("录制启动失败：" + out.recordingMessage() + "\n会议已开始，但本次可能没有可用的录制文件。");
            }
            refreshMinutesAsync();
        }, err -> {
            setBusy(false);
            view.setStartButtonText("开始会议");
            UiCommon.showError(err);
        });
    }

    /** 结束会议（仅主持人）：停录落盘 → markRecording → DB end → 信令 END → 停采集 → 触发纪要。 */
    public void onEnd() {
        if (closed || busy) {
            return;
        }
        if (!isHost) {
            FxUtil.errorAlert(MSG_HOST_ONLY);
            return;
        }
        Meeting m = this.meeting;
        if (m == null) {
            return;
        }
        if (m.getStatus() != MeetingStatus.ONGOING && !isEnded()) {
            FxUtil.infoAlert("提示", "会议尚未开始，无法结束（当前状态：" + UiCommon.statusLabel(m.getStatus()) + "）");
            return;
        }
        setBusy(true);
        view.setEndButtonText("正在结束并保存录制…");
        UiCommon.runAsync("结束会议", () -> {
            MeetingService ms = AppContext.getInstance().getMeetingService();
            RecordingService rs = this.recordingService;
            RecordingResult rr = null;
            if (rs != null) {
                rr = rs.stopAndWait(); // 最长约 13s：写 q → waitFor(8s) → taskkill
                this.recordingService = null;
            }
            boolean ok = rr != null && rr.ok();
            Meeting current = this.meeting != null ? this.meeting : m;
            int durationSec = 0;
            if (current.getActualStartTime() != null) {
                durationSec = (int) Math.max(0L, java.time.Duration.between(current.getActualStartTime(), LocalDateTime.now()).getSeconds());
            } else if (rr != null) {
                durationSec = (int) Math.max(0L, rr.elapsedMs() / 1000);
            }
            if (ok) {
                ms.markRecording(meetingNo, RecordingStatus.SAVED, rr.relativePath(), rr.bytes(), durationSec);
            } else {
                String rel = rr == null ? RecordingService.relativePathOf(meetingNo) : rr.relativePath();
                long bytes = rr == null ? 0L : rr.bytes();
                ms.markRecording(meetingNo, RecordingStatus.FAILED, rel, bytes, durationSec);
            }
            Meeting endedMeeting = ms.end(meetingNo, userId);
            try {
                if (client != null) {
                    client.endMeeting(meetingNo);
                }
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "媒体信令 END 失败（忽略，按数据库状态结束）：" + e.getMessage());
            }
            try {
                if (captureManager != null) {
                    captureManager.stopAll();
                }
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "停止采集异常：" + e.getMessage());
            }
            boolean triggered = false;
            String minutesError = null;
            if (ok) {
                try {
                    AppContext.getInstance().getMinutesService().generateAsync(meetingNo);
                    triggered = true;
                } catch (RuntimeException e) {
                    minutesError = UiCommon.errorText(e);
                    LOG.log(Level.WARNING, "触发纪要生成失败：" + minutesError);
                }
            }
            return new EndOutcome(endedMeeting, ok, rr, triggered, minutesError, durationSec);
        }, out -> {
            setBusy(false);
            view.setEndButtonText("结束会议");
            if (closed) {
                return;
            }
            this.meeting = out.meeting();
            this.ended = true;
            stopTicker();
            view.setRole(isHost);
            view.setReadOnlyEnded();
            RecordingResult rr = out.recording();
            if (out.recordingOk() && rr != null) {
                String msg = "会议已结束，录制文件已保存：" + rr.relativePath() + "（时长 "
                        + UiCommon.formatDuration(out.durationSec()) + "，大小 " + UiCommon.formatSize(rr.bytes()) + "）";
                view.setHint("会议已结束，录制文件：" + rr.relativePath(), false);
                String choice = showSavedDialog(msg, rr.relativePath());
                if ("打开所在文件夹".equals(choice)) {
                    UiCommon.openFileLocation(rr.relativePath());
                }
                if (out.triggeredMinutes()) {
                    view.setMinutesBanner("纪要生成中…（已触发本地 Whisper 转写，可离开会议室，稍后在「纪要查询」查看）", "pending");
                } else {
                    view.setMinutesBanner("纪要未能自动生成：" + (out.minutesError() == null ? "未知原因" : out.minutesError()), "fail");
                }
                refreshMinutesAsync();
            } else {
                String reason = rr == null ? "未找到录制进程（可能录制未成功启动）" : rr.message();
                FxUtil.errorAlert("录制文件异常，无法生成会议纪要\n（" + reason + "）");
                view.setMinutesBanner("录制文件异常，无法生成会议纪要（recording_status=FAILED）", "fail");
                view.setRegenerateEnabled(false);
                view.setOpenMinutesVisible(false);
                refreshMinutesAsync();
            }
        }, err -> {
            setBusy(false);
            view.setEndButtonText("结束会议");
            UiCommon.showError(err);
        });
    }

    /** 重新生成纪要（仅主持人；DONE 需二次确认）。 */
    public void onRegenerate() {
        if (closed) {
            return;
        }
        if (!isHost) {
            FxUtil.errorAlert(MSG_HOST_ONLY);
            return;
        }
        Minutes m = this.minutes;
        if (m == null || m.getId() == null) {
            FxUtil.infoAlert("提示", "该会议暂无纪要记录，无法重新生成");
            return;
        }
        MinutesService svc = AppContext.getInstance().getMinutesService();
        boolean generating;
        try {
            generating = svc.isGenerating(meetingNo);
        } catch (RuntimeException e) {
            generating = false;
        }
        if (generating || m.getStatus() == MinutesStatus.PENDING) {
            FxUtil.infoAlert("提示", "纪要正在生成中，请稍候…（生成中「重新生成纪要」不可用）");
            return;
        }
        if (m.getStatus() == MinutesStatus.DONE
                && !FxUtil.confirmAlert("重新生成纪要", "重新生成将覆盖已有纪要文件与入库文本，是否继续？")) {
            return;
        }
        view.setRegenerateEnabled(false);
        view.setOpenMinutesVisible(false);
        view.setMinutesBanner("纪要生成中…（正在重新生成，转写完成后自动刷新）", "pending");
        final long minutesId = m.getId();
        UiCommon.runAsync("重新生成纪要", () -> {
            svc.retry(minutesId, userId);
            return Boolean.TRUE;
        }, ok -> {
            LOG.info("纪要重新生成任务已提交：meetingNo=" + meetingNo);
            refreshMinutesAsync();
        }, err -> {
            UiCommon.showError(err);
            refreshMinutesAsync();
        });
    }

    /** 「离开会议室」按钮。 */
    public void onLeave() {
        if (hostEndingGuard()) {
            return;
        }
        if (!isHost && isOngoing()) {
            if (!FxUtil.confirmAlert("离开会议室", "会议仍在进行中，确定要离开会议室吗？离开后可在「我的会议」重新进入。")) {
                return;
            }
        }
        dispose();
    }

    /** 窗口关闭请求（X）：进行中的主持人必须先「结束会议」，否则拦截。 */
    public void handleCloseRequest(WindowEvent e) {
        if (closed) {
            return;
        }
        if (hostEndingGuard()) {
            if (e != null) {
                e.consume();
            }
            return;
        }
        if (!isHost && isOngoing()) {
            if (!FxUtil.confirmAlert("离开会议室", "会议仍在进行中，确定要离开会议室吗？")) {
                if (e != null) {
                    e.consume();
                }
                return;
            }
        }
        dispose();
    }

    /** 主持人离开守卫：会议进行中先结束会议（保存录制并触发纪要）。 */
    private boolean hostEndingGuard() {
        if (isHost && isOngoing()) {
            FxUtil.infoAlert("会议尚未结束", "会议正在进行中：请先点击「结束会议」保存录制文件并触发纪要生成，再离开会议室。");
            return true;
        }
        return false;
    }

    /** 释放资源（后台线程）：停采集 → 退信令/关客户端 → 写离开记录 → 关窗并刷新列表。 */
    public void dispose() {
        if (closed) {
            return;
        }
        closed = true;
        stopTicker();
        AppEventBus.getInstance().unsubscribe(MeetingChangedEvent.class, meetingChangedHandler);
        AppEventBus.getInstance().unsubscribe(MinutesReadyEvent.class, minutesReadyHandler);
        AppEventBus.getInstance().unsubscribe(MinutesFailedEvent.class, minutesFailedHandler);

        Thread t = new Thread(() -> {
            try {
                if (captureManager != null) {
                    captureManager.stopAll();
                }
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "停止采集异常：" + e.getMessage());
            }
            try {
                if (client != null) {
                    client.leave();
                    client.close();
                }
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "关闭媒体客户端异常：" + e.getMessage());
            }
            try {
                Meeting m = this.meeting;
                if (m != null && m.getStatus() != MeetingStatus.ENDED) {
                    AppContext.getInstance().getMeetingService().leave(meetingNo, userId);
                }
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "写离开记录失败：" + e.getMessage());
            }
            LOG.info("已离开会议室：meetingNo=" + meetingNo);
            FxUtil.runLater(() -> {
                view.closeWindow();
                if (main != null) {
                    main.refreshMeetingsQuietly();
                }
            });
        }, "room-dispose");
        t.setDaemon(true);
        t.start();
    }

    // ============================================================ MediaListener（后台线程回调）

    @Override
    public void onVideoFrame(VideoFrame frame) {
        if (closed || frame == null || frame.jpeg() == null) {
            return;
        }
        if (frame.isScreen()) {
            pendingScreen.set(frame);
        } else if (frame.isCamera()) {
            pendingCamera.set(frame);
        } else {
            return;
        }
        if (drainScheduled.compareAndSet(false, true)) {
            FxUtil.runLater(this::drainFrames);
        }
    }

    /** FX 线程：每路只解码最新一帧（旧帧直接丢弃，保证实时性）。 */
    private void drainFrames() {
        drainScheduled.set(false);
        if (closed) {
            return;
        }
        VideoFrame s = pendingScreen.getAndSet(null);
        if (s != null) {
            decodeAndShow(s, true);
        }
        VideoFrame c = pendingCamera.getAndSet(null);
        if (c != null) {
            decodeAndShow(c, false);
        }
    }

    private void decodeAndShow(VideoFrame f, boolean screen) {
        try {
            Image img = screen
                    ? new Image(new ByteArrayInputStream(f.jpeg()), 960, 540, true, true)
                    : new Image(new ByteArrayInputStream(f.jpeg()), 240, 135, true, true);
            if (img.isError() || img.getWidth() <= 0) {
                return;
            }
            if (screen) {
                view.setScreenImage(img);
            } else {
                view.setCameraImage(img);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "视频帧解码失败：" + e.getMessage());
        }
    }

    @Override
    public void onAudioFrame(AudioFrame frame) {
        // 音频已由 MediaClient 内置 AudioPlayer 播放（受 media.audio.playback 控制），界面不处理
    }

    @Override
    public void onMembers(List<MemberView> members) {
        if (closed || members == null) {
            return;
        }
        List<MemberView> copy = List.copyOf(members);
        FxUtil.runLater(() -> {
            if (!closed) {
                view.setMembers(copy);
            }
        });
    }

    @Override
    public void onMeetingState(String no, String status) {
        if (closed || no == null || !no.equals(meetingNo)) {
            return;
        }
        FxUtil.runLater(() -> {
            if (!closed) {
                applySignalStatus(status);
            }
        });
    }

    private void applySignalStatus(String status) {
        MeetingStatus st = MeetingStatus.fromString(status);
        if (st == null) {
            return;
        }
        if (st == view.currentStatus()) {
            return;
        }
        if (st == MeetingStatus.ONGOING) {
            if (timerBase == null) {
                timerBase = meeting != null && meeting.getActualStartTime() != null
                        ? meeting.getActualStartTime() : LocalDateTime.now();
            }
            view.setStatus(st);
            startTicker();
            updatePlaceholders();
            refreshMeetingAsync();
        } else if (st == MeetingStatus.ENDED) {
            ended = true;
            stopTicker();
            view.setRole(isHost);
            view.setReadOnlyEnded();
            refreshMeetingAsync();
            refreshMinutesAsync();
        } else {
            view.setStatus(st);
        }
    }

    @Override
    public void onMediaStateChanged(int memberId, boolean screen, boolean camera, boolean mic) {
        // 冗余回调：onMembers 随后会带完整媒体开关刷新列表
    }

    @Override
    public void onSignalError(String code, String message) {
        if (closed) {
            return;
        }
        FxUtil.runLater(() -> {
            if (closed) {
                return;
            }
            if (isEnded()) {
                // 会议结束后服务端 5s 关闭房间连接属正常流程
                LOG.info("会议已结束，忽略信令断开：" + message);
                return;
            }
            LOG.warning("信令异常 code=" + code + " message=" + message);
            view.setHint("信令连接异常：" + message + "（会议可能无法同步状态，请检查媒体服务）", true);
            if (signalAlerted.compareAndSet(false, true)) {
                FxUtil.errorAlert("会议信令异常：" + message);
            }
        });
    }

    // ============================================================ 本机设备选择（摄像头 / 麦克风 手动切换）

    /** FX 线程：把 deviceInfo 的候选列表与当前选中项同步到会议室右侧「本机设备」面板。 */
    private void applyDeviceOptions(MediaDeviceInfo di) {
        if (closed || di == null) {
            return;
        }
        view.setDeviceChoices(di.cameraNames(), di.cameraName(), di.micNames(), di.micName());
    }

    private void switchCameraDevice(String name) {
        if (closed || name == null || name.isBlank()) {
            return;
        }
        MediaDeviceInfo old = this.deviceInfo;
        if (name.equals(old.cameraName())) {
            return;
        }
        MediaDeviceInfo next = new MediaDeviceInfo(name, old.micName(), true, old.micUsable(),
                old.cameraNames(), old.micNames());
        applyDeviceChange("摄像头", old, next, "已切换摄像头：" + name);
    }

    private void switchMicDevice(String name) {
        if (closed || name == null || name.isBlank()) {
            return;
        }
        MediaDeviceInfo old = this.deviceInfo;
        if (name.equals(old.micName())) {
            return;
        }
        MediaDeviceInfo next = new MediaDeviceInfo(old.cameraName(), name, old.cameraUsable(), true,
                old.cameraNames(), old.micNames());
        applyDeviceChange("麦克风", old, next, "已切换麦克风：" + name);
    }

    /** 后台：更新采集设备的 deviceInfo；当前正在采集的那一路会停旧进程并按新设备重启。 */
    private void applyDeviceChange(String label, MediaDeviceInfo old, MediaDeviceInfo next, String okMsg) {
        if (closed) {
            return;
        }
        this.deviceInfo = next;
        CaptureManager cm = this.captureManager;
        if (cm == null) {
            return;
        }
        UiCommon.runAsync("切换" + label, () -> {
            cm.updateDeviceInfo(next);
            return cm.state();
        }, actual -> {
            if (closed) {
                return;
            }
            this.localDesired = actual.copy();
            view.setLocalMedia(actual.isScreen(), actual.isCamera(), actual.isMic());
            updatePlaceholders();
            view.setHint(okMsg, false);
            LOG.info("设备切换成功：" + okMsg);
        }, err -> {
            if (closed) {
                return;
            }
            this.deviceInfo = old;
            applyDeviceOptions(old);
            view.setHint("切换" + label + "失败：" + UiCommon.errorText(err), true);
            LOG.warning("设备切换失败：" + UiCommon.errorText(err));
        });
    }

    /** 重新探测本机摄像头 / 麦克风候选列表（后台 ffmpeg -list_devices），保留仍可用的当前选择。 */
    private void refreshDevices() {
        if (closed) {
            return;
        }
        UiCommon.runAsync("刷新设备", DeviceDetector::detect, di -> {
            if (closed || di == null) {
                return;
            }
            MediaDeviceInfo old = this.deviceInfo;
            String cam = old.cameraName() != null && di.cameraNames().contains(old.cameraName())
                    ? old.cameraName() : di.cameraName();
            String mic = old.micName() != null && di.micNames().contains(old.micName())
                    ? old.micName() : di.micName();
            MediaDeviceInfo merged = new MediaDeviceInfo(cam, mic,
                    cam != null && !cam.isBlank(), mic != null && !mic.isBlank(),
                    di.cameraNames(), di.micNames());
            boolean changed = !java.util.Objects.equals(cam, old.cameraName())
                    || !java.util.Objects.equals(mic, old.micName());
            this.deviceInfo = merged;
            try {
                if (changed && captureManager != null) {
                    captureManager.updateDeviceInfo(merged);
                }
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "刷新设备后重启采集失败：" + e.getMessage(), e);
            }
            applyDeviceOptions(merged);
            view.setHint("设备列表已刷新：摄像头 " + di.cameraNames().size() + " 个，麦克风 " + di.micNames().size() + " 个", false);
        }, err -> {
            if (!closed) {
                view.setHint("刷新设备失败：" + UiCommon.errorText(err), true);
            }
        });
    }

    // ============================================================ 内部刷新逻辑

    private void handleCaptureNotice(String message) {
        if (closed) {
            return;
        }
        LOG.info("采集提示：" + message);
        CaptureManager cm = this.captureManager;
        if (cm != null) {
            MediaState st = cm.state();
            this.localDesired = st.copy();
            view.setLocalMedia(st.isScreen(), st.isCamera(), st.isMic());
        }
        updatePlaceholders();
        FxUtil.infoAlert("设备提示", message);
    }

    /** 依据本端采集状态更新占位文案（本端画面不回显：MediaClient 会丢弃自己发送的帧）。 */
    private void updatePlaceholders() {
        if (closed) {
            return;
        }
        if (isEnded()) {
            view.setScreenPlaceholder("会议已结束");
            view.setCameraPlaceholder("会议已结束");
            return;
        }
        MediaState st = captureManager != null ? captureManager.state() : localDesired;
        boolean ongoing = view.currentStatus() == MeetingStatus.ONGOING;
        if (isHost) {
            if (ongoing) {
                view.setScreenPlaceholder(st.isScreen()
                        ? "正在共享屏幕（本端不回显；其他参会人可见）"
                        : "未共享屏幕：勾选底部「共享屏幕」后开始采集并发送给其他参会人");
            } else {
                view.setScreenPlaceholder(st.isScreen()
                        ? "已开启屏幕共享，开始会议后发送给其他参会人"
                        : "未开启屏幕共享：勾选底部「共享屏幕」");
            }
            view.setCameraPlaceholder(st.isCamera()
                    ? "摄像头已开启 · 本端不回显"
                    : "摄像头未开启");
        } else {
            view.setScreenPlaceholder(ongoing ? "等待主持人共享屏幕…" : "会议开始后可看到主持人共享的屏幕");
            view.setCameraPlaceholder(st.isCamera()
                    ? "摄像头已开启 · 本端不回显"
                    : "摄像头未开启");
        }
    }

    private void updatePlaceholdersSafe() {
        try {
            updatePlaceholders();
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "更新占位文案失败：" + e.getMessage());
        }
    }

    /** 后台刷新会议（状态/录制落盘），FX 更新界面。 */
    private void refreshMeetingAsync() {
        if (closed) {
            return;
        }
        UiCommon.runAsync("刷新会议状态", () -> AppContext.getInstance().getMeetingService().findByNo(meetingNo), m -> {
            if (closed || m == null) {
                return;
            }
            this.meeting = m;
            MeetingStatus st = m.getStatus() == null ? MeetingStatus.SCHEDULED : m.getStatus();
            if (st == MeetingStatus.ENDED) {
                this.ended = true;
                if (view.currentStatus() != MeetingStatus.ENDED) {
                    stopTicker();
                    view.setRole(isHost);
                    view.setReadOnlyEnded();
                }
            } else if (st != view.currentStatus()) {
                view.setStatus(st);
                if (st == MeetingStatus.ONGOING) {
                    if (timerBase == null) {
                        timerBase = m.getActualStartTime() != null ? m.getActualStartTime() : LocalDateTime.now();
                    }
                    startTicker();
                    updatePlaceholdersSafe();
                }
            }
        }, err -> LOG.log(Level.FINE, "刷新会议状态失败：" + UiCommon.errorText(err)));
    }

    /** 异步刷新纪要状态条。 */
    private void refreshMinutesAsync() {
        if (closed) {
            return;
        }
        UiCommon.runAsync("刷新纪要状态", () -> {
            MinutesService svc = AppContext.getInstance().getMinutesService();
            Minutes m = svc.findByMeetingNo(meetingNo);
            boolean generating = svc.isGenerating(meetingNo);
            return new MinutesSnapshot(m, generating);
        }, snap -> {
            if (closed) {
                return;
            }
            this.minutes = snap.minutes();
            applyMinutes(snap);
        }, err -> LOG.log(Level.FINE, "刷新纪要状态失败：" + UiCommon.errorText(err)));
    }

    /** 应用纪要状态快照到右侧纪要状态条。 */
    private void applyMinutes(MinutesSnapshot snap) {
        if (closed || snap == null) {
            return;
        }
        Minutes m = snap.minutes();
        boolean generating = snap.generating();
        boolean endedNow = isEnded();
        MinutesStatus st = m == null ? null : m.getStatus();

        if (generating || st == MinutesStatus.PENDING) {
            if (!generating && endedNow) {
                // 进程重启等导致 PENDING 但没有任务在跑：提示可重新生成
                view.setMinutesBanner("上次纪要生成未完成（状态=生成中），可点击「重新生成纪要」重新生成", "pending");
                view.setOpenMinutesVisible(false);
                view.setRegenerateEnabled(isHost && m != null && m.getId() != null);
                return;
            }
            view.setMinutesBanner("纪要生成中…（本地 Whisper 转写中，可离开会议室，稍后在「纪要查询」查看）", "pending");
            view.setOpenMinutesVisible(false);
            view.setRegenerateEnabled(false);
            return;
        }
        if (m == null) {
            view.setMinutesBanner(endedNow
                    ? "该会议暂无纪要记录（可能录制文件异常未触发生成）"
                    : "会议结束后自动生成纪要（本地 Whisper）", "info");
            view.setOpenMinutesVisible(false);
            view.setRegenerateEnabled(false);
            return;
        }
        if (st == MinutesStatus.DONE) {
            String text = "纪要已生成：" + (m.getWordCount() == null ? 0 : m.getWordCount()) + " 字，转写耗时 "
                    + UiCommon.formatMillisAsSeconds(m.getTranscribeMs())
                    + "，模型 " + (m.getModel() == null || m.getModel().isBlank() ? "—" : m.getModel())
                    + "（可点击「查看纪要」阅读全文）";
            view.setMinutesBanner(text, "ok");
            view.setOpenMinutesVisible(true);
            view.setRegenerateEnabled(isHost && endedNow);
            return;
        }
        // FAILED
        view.setMinutesBanner("纪要生成失败：" + (m.getErrorMsg() == null ? "未知原因" : m.getErrorMsg())
                + "，可点击「重新生成纪要」重试", "fail");
        view.setOpenMinutesVisible(false);
        view.setRegenerateEnabled(isHost && endedNow);
    }

    private void onMinutesReady() {
        refreshMinutesAsync();
        Meeting m = this.meeting;
        String title = m == null || m.getTitle() == null ? meetingNo : m.getTitle();
        FxUtil.infoAlert("会议纪要", "《" + title + "》纪要已生成");
    }

    private void onMinutesFailed(String errorMsg) {
        refreshMinutesAsync();
        FxUtil.errorAlert("纪要生成失败：" + (errorMsg == null ? "未知原因" : errorMsg));
    }

    // ============================================================ 录制计时

    private void startTicker() {
        if (ticker != null) {
            view.setRecording(true, elapsedText());
            view.setCountdown(true, countdownText(), countdownWarn());
            return;
        }
        ticker = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (closed) {
                return;
            }
            if (view.currentStatus() == MeetingStatus.ONGOING) {
                view.setRecording(true, elapsedText());
                view.setCountdown(true, countdownText(), countdownWarn());
            }
        }));
        ticker.setCycleCount(Animation.INDEFINITE);
        ticker.play();
        view.setRecording(true, elapsedText());
        view.setCountdown(true, countdownText(), countdownWarn());
    }

    private void stopTicker() {
        if (ticker != null) {
            ticker.stop();
            ticker = null;
        }
        view.setRecording(false, null);
        view.setCountdown(false, null, false);
    }

    /** 会前在会议室「会议时长」下拉选择的倒计时总秒数（仅当次会话有效；-1 表示用配置默认）。 */
    private volatile long countdownTotalOverride = -1L;

    /** 配置默认的会议倒计时时长（秒）：meeting.countdown.seconds，默认 3600（60 分钟）。 */
    private long defaultCountdownSeconds() {
        int def = 3600;
        try {
            def = com.wbu.smartmeeting.util.Config.getInt("meeting.countdown.seconds", 3600);
        } catch (RuntimeException ignored) {
        }
        return Math.max(60L, def);
    }

    /** 会议倒计时总时长（秒）：优先取会前用户所选，否则配置默认。 */
    private long countdownTotalSeconds() {
        long over = countdownTotalOverride;
        return over >= 60L ? over : defaultCountdownSeconds();
    }

    /** FX 线程：初始化「会议时长」下拉候选（15/30/45/60/90/120 分钟 + 配置默认）与当前值。 */
    private void applyDurationOptions() {
        int defMin = (int) Math.max(1, Math.round(defaultCountdownSeconds() / 60.0));
        java.util.List<Integer> opts = new java.util.ArrayList<>(java.util.List.of(15, 30, 45, 60, 90, 120));
        if (!opts.contains(defMin)) {
            opts.add(defMin);
            java.util.Collections.sort(opts);
        }
        long over = countdownTotalOverride;
        int cur = over >= 60L ? (int) Math.max(1, Math.round(over / 60.0)) : defMin;
        view.setDurationOptions(opts, cur);
    }

    /** 会前调整会议时长（仅主持人待开始可调）：即时生效于之后开始的倒计时。 */
    private void onDurationChanged(Integer minutes) {
        if (closed || minutes == null || minutes <= 0 || !isHost) {
            return;
        }
        MeetingStatus cur = view.currentStatus();
        if (cur != null && cur != MeetingStatus.SCHEDULED) {
            return;
        }
        this.countdownTotalOverride = minutes * 60L;
        view.setHint("会议时长已设为 " + minutes + " 分钟（开始会议后按此倒计时）", false);
        LOG.info("会议倒计时时长设置为 " + minutes + " 分钟（meetingNo=" + meetingNo + "）");
    }

    private long countdownRemainSeconds() {
        LocalDateTime base = timerBase;
        long elapsed = base == null ? 0L : Math.max(0L, java.time.Duration.between(base, LocalDateTime.now()).getSeconds());
        return countdownTotalSeconds() - elapsed;
    }

    private String countdownText() {
        long remain = countdownRemainSeconds();
        if (remain >= 0) {
            return "会议倒计时 " + UiCommon.formatDuration(remain);
        }
        return "会议已超时 " + UiCommon.formatDuration(-remain);
    }

    private boolean countdownWarn() {
        return countdownRemainSeconds() <= 300L;
    }

    private String elapsedText() {
        LocalDateTime base = timerBase;
        long sec = base == null ? 0L : Math.max(0L, java.time.Duration.between(base, LocalDateTime.now()).getSeconds());
        return UiCommon.formatDuration(sec);
    }

    // ============================================================ 辅助

    private void setBusy(boolean busy) {
        this.busy = busy;
        view.setBusy(busy);
    }

    private boolean isEnded() {
        return ended || view.currentStatus() == MeetingStatus.ENDED
                || (meeting != null && meeting.getStatus() == MeetingStatus.ENDED);
    }

    private boolean isOngoing() {
        return !isEnded() && view.currentStatus() == MeetingStatus.ONGOING;
    }

    /** 已结束只读模式下，从数据库加载参会人（无媒体成员）。 */
    private void fillMembersFromDb() {
        UiCommon.runAsync("加载参会人", () -> AppContext.getInstance().getMeetingService().listMembers(meetingNo), list -> {
            if (closed) {
                return;
            }
            List<MemberView> views = new ArrayList<>();
            int id = 1;
            for (MeetingMember mm : list) {
                views.add(new MemberView(id++, mm.getUserId() == null ? 0L : mm.getUserId(),
                        mm.getMemberName() == null ? "?" : mm.getMemberName(), mm.isHost(), false, false, false));
            }
            view.setMembers(views);
            for (MeetingMember mm : list) {
                if (mm.isHost()) {
                    view.setHostName(mm.getMemberName());
                    break;
                }
            }
        }, err -> LOG.log(Level.FINE, "加载参会人失败：" + UiCommon.errorText(err)));
    }

    private String resolveHostName(Meeting m, boolean host) {
        if (host) {
            return user.getMemberName();
        }
        try {
            if (m == null || m.getHostUserId() == null) {
                return "—";
            }
            for (MeetingMember mm : AppContext.getInstance().getMeetingService().listMembers(meetingNo)) {
                if (mm.isHost()) {
                    return mm.getMemberName() == null ? "—" : mm.getMemberName();
                }
            }
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "解析主持人姓名失败：" + e.getMessage());
        }
        return "—";
    }

    /** 结束会议成功后的提示弹窗：会议已结束 + 录制文件 + [打开所在文件夹] / [确定]。 */
    private String showSavedDialog(String message, String relativePath) {
        javafx.scene.layout.VBox content = new javafx.scene.layout.VBox(12,
                UiCommon.h2("会议已结束"),
                UiCommon.wrapLabel(message, "text-value"),
                UiCommon.cardFlat(
                        UiCommon.kvRow("录制文件", relativePath),
                        UiCommon.kvRow("会议时长", "已写入 t_meeting.duration_sec 与 t_meeting.recording_size"),
                        UiCommon.kvRow("下一步", "录制有效 → 自动触发生成会议纪要（本地 Whisper 转写）；状态见右侧纪要状态条")),
                UiCommon.hint("录制由主持人端 FFmpeg 完成（H.264 + AAC，MP4），保存在 storage.root/recordings 目录。"));
        return UiCommon.showModalDialog(UiCommon.windowOf(view), "会议已结束", content, 560,
                "打开所在文件夹|btn-primary", "确定|btn-secondary");
    }

    /** 回读 DB 前的本地占位已不再需要（直接写状态条文案）。 */

    // ============================================================ 内部结果载体

    private record InitialResult(Meeting meeting, boolean host, String hint) {
    }

    private record StartOutcome(Meeting meeting, boolean recordingOk, String recordingMessage) {
    }

    private record EndOutcome(Meeting meeting, boolean recordingOk, RecordingResult recording,
                              boolean triggeredMinutes, String minutesError, int durationSec) {
    }

    private record MinutesSnapshot(Minutes minutes, boolean generating) {
    }
}
