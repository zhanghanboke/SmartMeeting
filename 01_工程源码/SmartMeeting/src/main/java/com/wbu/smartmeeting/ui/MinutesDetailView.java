package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.AppEventBus;
import com.wbu.smartmeeting.event.MinutesFailedEvent;
import com.wbu.smartmeeting.event.MinutesReadyEvent;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.MinutesStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;
import com.wbu.smartmeeting.service.MinutesService;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.FileUtil;
import com.wbu.smartmeeting.util.FxUtil;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 纪要详情（只读）：头部元信息（会议主题/会议号/主持人/参会人/起止时间/录制文件/转写模型/关键词/字数/耗时）
 * + 只读 {@link TextArea} 正文 +「打开文件所在目录」+「重新生成纪要」（仅主持人，二次确认）。
 *
 * <p>文本来自 {@code MinutesService.readContentFile(minutes)}（文件丢失时回退库内 content 并提示）；
 * 订阅 {@code MinutesReadyEvent / MinutesFailedEvent} 自动刷新。</p>
 */
public final class MinutesDetailView extends BorderPane {

    private static final Logger LOG = AppLogger.getLogger(MinutesDetailView.class);

    private final MainView main;
    private final String meetingNo;
    private final String keyword;

    private final Label titleLabel = UiCommon.label("会议纪要", "text-h2");
    private final Label statusBadge = UiCommon.badge("加载中", "gray");
    private final Label noticeLabel = UiCommon.wrapLabel("", "text-error");
    private final Label noLabel = UiCommon.label("—", "kv-val");
    private final Label hostLabel = UiCommon.label("—", "kv-val");
    private final Label membersLabel = UiCommon.label("—", "kv-val");
    private final Label startLabel = UiCommon.label("—", "kv-val");
    private final Label endLabel = UiCommon.label("—", "kv-val");
    private final Label recordingLabel = UiCommon.label("—", "kv-val");
    private final Label modelLabel = UiCommon.label("—", "kv-val");
    private final Label keywordsLabel = UiCommon.label("—", "kv-val");
    private final Label wordCountLabel = UiCommon.label("—", "kv-val");
    private final Label transcribeLabel = UiCommon.label("—", "kv-val");
    private final Label genTimeLabel = UiCommon.label("—", "kv-val");

    private final Button regenerateButton = UiCommon.secondaryButton("重新生成纪要");
    private final Button openDirButton = UiCommon.secondaryButton("打开文件所在目录");
    private final Button closeButton = UiCommon.secondaryButton("关 闭");
    private final TextArea contentArea = new TextArea();

    private Stage stage;
    private Meeting meeting;
    private Minutes minutes;
    private boolean isHost;
    private boolean loading;

    private final Consumer<MinutesReadyEvent> readyHandler;
    private final Consumer<MinutesFailedEvent> failedHandler;

    public MinutesDetailView(MainView main, String meetingNo, String keyword) {
        this.main = main;
        this.meetingNo = meetingNo == null ? "" : meetingNo;
        this.keyword = keyword == null ? "" : keyword;
        this.readyHandler = e -> {
            if (e != null && this.meetingNo.equals(e.meetingNo())) {
                loadAsync();
            }
        };
        this.failedHandler = e -> {
            if (e != null && this.meetingNo.equals(e.meetingNo())) {
                loadAsync();
            }
        };
        getStyleClass().add("minutes-detail");
        setTop(buildHeader());
        setCenter(buildContent());
        setBottom(buildFooter());
    }

    // ------------------------------------------------------------ 生命周期

    /** 由 MainView 在窗口创建后调用：记录窗口、订阅事件、异步加载数据。 */
    public void start(Stage stage) {
        this.stage = stage;
        AppEventBus.getInstance().subscribe(MinutesReadyEvent.class, readyHandler);
        AppEventBus.getInstance().subscribe(MinutesFailedEvent.class, failedHandler);
        stage.setOnHidden(e -> dispose());
        loadAsync();
    }

    private void dispose() {
        try {
            AppEventBus.getInstance().unsubscribe(MinutesReadyEvent.class, readyHandler);
            AppEventBus.getInstance().unsubscribe(MinutesFailedEvent.class, failedHandler);
        } catch (RuntimeException ignored) {
            // 忽略退订异常
        }
    }

    // ------------------------------------------------------------ 布局

    private VBox buildHeader() {
        regenerateButton.setOnAction(e -> doRegenerate());
        openDirButton.setOnAction(e -> {
            if (minutes == null || minutes.getFilePath() == null || minutes.getFilePath().isBlank()) {
                FxUtil.infoAlert("提示", "该会议暂无纪要文件记录");
                return;
            }
            UiCommon.openFileLocation(minutes.getFilePath());
        });
        regenerateButton.setDisable(true);
        openDirButton.setDisable(true);

        HBox titleRow = new HBox(12, titleLabel, statusBadge, UiCommon.hSpacer(), regenerateButton, openDirButton);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        noticeLabel.setVisible(false);
        noticeLabel.setManaged(false);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(7);
        ColumnConstraints k1 = new ColumnConstraints();
        k1.setMinWidth(66);
        k1.setPrefWidth(66);
        ColumnConstraints v1 = new ColumnConstraints();
        v1.setMinWidth(300);
        v1.setPrefWidth(360);
        ColumnConstraints k2 = new ColumnConstraints();
        k2.setMinWidth(66);
        k2.setPrefWidth(66);
        ColumnConstraints v2 = new ColumnConstraints();
        v2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(k1, v1, k2, v2);

        addRow(grid, 0, "会议号", noLabel, "主持人", hostLabel);
        addRow(grid, 1, "开始时间", startLabel, "结束时间", endLabel);
        addRow(grid, 2, "录制文件", recordingLabel, "转写模型", modelLabel);
        addSpanRow(grid, 3, "参 会 人", membersLabel);
        addSpanRow(grid, 4, "关 键 词", keywordsLabel);
        addRow(grid, 5, "字    数", wordCountLabel, "转写耗时", transcribeLabel);
        addSpanRow(grid, 6, "生成时间", genTimeLabel);

        VBox header = new VBox(10, titleRow, noticeLabel, grid);
        header.setPadding(new Insets(18, 24, 10, 24));
        return header;
    }

    private void addRow(GridPane grid, int row, String k1, Label v1, String k2, Label v2) {
        grid.add(UiCommon.label(k1, "kv-key"), 0, row);
        grid.add(v1, 1, row);
        grid.add(UiCommon.label(k2, "kv-key"), 2, row);
        grid.add(v2, 3, row);
    }

    private void addSpanRow(GridPane grid, int row, String key, Label value) {
        grid.add(UiCommon.label(key, "kv-key"), 0, row);
        grid.add(value, 1, row, 3, 1);
        value.setMaxWidth(Double.MAX_VALUE);
    }

    private VBox buildContent() {
        contentArea.setEditable(false);
        contentArea.setWrapText(true);
        contentArea.getStyleClass().add("room-transcript");
        contentArea.setPromptText("加载中…");
        VBox box = new VBox(contentArea);
        VBox.setVgrow(contentArea, Priority.ALWAYS);
        box.setPadding(new Insets(4, 24, 8, 24));
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private HBox buildFooter() {
        closeButton.setOnAction(e -> {
            if (stage != null) {
                stage.close();
            }
        });
        Label hint = UiCommon.wrapLabel("本纪要正文由本地 Whisper 自动转写生成，未经人工校对，仅供回忆参考；关键结论请以录音/录像文件为准。", "text-hint");
        HBox.setHgrow(hint, Priority.ALWAYS);
        hint.setMaxWidth(Double.MAX_VALUE);
        HBox footer = new HBox(12, hint, closeButton);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(8, 24, 16, 24));
        return footer;
    }

    // ------------------------------------------------------------ 数据加载

    /** 异步加载会议、纪要、正文（文件丢失时回退库内正文并提示）。 */
    public void loadAsync() {
        if (loading) {
            return;
        }
        loading = true;
        regenerateButton.setDisable(true);
        UiCommon.runAsync("加载会议纪要详情", () -> {
            Meeting m = null;
            Minutes mn = null;
            List<MeetingMember> members = new ArrayList<>();
            String text = null;
            boolean fileMissing = false;
            String readError = null;
            try {
                m = AppContext.getInstance().getMeetingService().findByNo(meetingNo);
            } catch (RuntimeException e) {
                readError = "会议信息读取失败：" + UiCommon.errorText(e);
            }
            try {
                members.addAll(AppContext.getInstance().getMeetingService().listMembers(meetingNo));
            } catch (RuntimeException ignored) {
                // 成员读取失败不影响正文展示
            }
            try {
                mn = AppContext.getInstance().getMinutesService().findByMeetingNo(meetingNo);
                if (mn != null) {
                    try {
                        if (mn.getFilePath() != null && !mn.getFilePath().isBlank()) {
                            Path p = FileUtil.resolveSafe(mn.getFilePath());
                            fileMissing = !Files.exists(p);
                        }
                    } catch (RuntimeException ignored) {
                        fileMissing = true;
                    }
                    try {
                        text = AppContext.getInstance().getMinutesService().readContentFile(mn);
                    } catch (RuntimeException e) {
                        readError = UiCommon.errorText(e);
                        text = mn.getContent();
                    }
                }
            } catch (RuntimeException e) {
                readError = "纪要读取失败：" + UiCommon.errorText(e);
            }
            return new Object[]{m, mn, members, text, fileMissing, readError};
        }, result -> {
            loading = false;
            apply((Meeting) result[0], (Minutes) result[1],
                    castMembers(result[2]), (String) result[3], Boolean.TRUE.equals(result[4]), (String) result[5]);
        }, err -> {
            loading = false;
            noticeLabel.setText("加载失败：" + UiCommon.errorText(err));
            noticeLabel.setVisible(true);
            noticeLabel.setManaged(true);
            contentArea.setPromptText("");
            FxUtil.errorAlert("加载会议纪要失败：" + UiCommon.errorText(err));
        });
    }

    @SuppressWarnings("unchecked")
    private static List<MeetingMember> castMembers(Object o) {
        return o instanceof List<?> list ? (List<MeetingMember>) list : new ArrayList<>();
    }

    private void apply(Meeting m, Minutes mn, List<MeetingMember> members, String text,
                       boolean fileMissing, String readError) {
        this.meeting = m;
        this.minutes = mn;
        long me = SessionContext.get().userId();
        this.isHost = m != null && m.getHostUserId() != null && m.getHostUserId() == me;

        titleLabel.setText(m == null ? (mn == null ? "会议纪要" : mn.getTitle()) : m.getTitle());
        noLabel.setText(meetingNo);

        String hostName = "—";
        StringBuilder names = new StringBuilder();
        for (MeetingMember mm : members) {
            if (mm.isHost()) {
                hostName = mm.getMemberName();
            }
            if (names.length() > 0) {
                names.append("、");
            }
            names.append(mm.getMemberName() == null ? "?" : mm.getMemberName());
            if (mm.isHost()) {
                names.append("（主持人）");
            }
        }
        hostLabel.setText(hostName);
        membersLabel.setText(names.length() == 0 ? "—" : names.toString());
        startLabel.setText(m == null ? "—" : UiCommon.formatTime(m.getActualStartTime()));
        endLabel.setText(m == null ? "—" : UiCommon.formatTime(m.getActualEndTime()));
        recordingLabel.setText(m == null || m.getRecordingPath() == null || m.getRecordingPath().isBlank()
                ? "—" : m.getRecordingPath());

        if (mn == null) {
            statusBadge.setText("尚未生成");
            statusBadge.getStyleClass().removeAll("badge-green", "badge-gray", "badge-blue", "badge-red", "badge-amber");
            statusBadge.getStyleClass().add("badge-gray");
            modelLabel.setText("—");
            keywordsLabel.setText("—");
            wordCountLabel.setText("—");
            transcribeLabel.setText("—");
            genTimeLabel.setText("—");
            contentArea.setText("该会议尚未生成会议纪要。\n\n"
                    + "会议结束并成功保存录制文件后，系统会自动调用本地 Whisper 转写生成纪要；"
                    + "若生成失败，主持人可在会议室页或本页点击「重新生成纪要」重试。");
            openDirButton.setDisable(true);
            // H1：无纪要行但会议已结束、本人是主持人且录制有效（SAVED）→ 开放「生成纪要」入口
            boolean canGenerate = isHost && m != null && m.getStatus() == MeetingStatus.ENDED
                    && m.getRecordingStatus() == RecordingStatus.SAVED;
            if (canGenerate) {
                regenerateButton.setText("生成纪要");
                regenerateButton.setDisable(false);
                setNotice("该会议录制文件有效，但尚未生成纪要；可点击右上角「生成纪要」立即转写生成。", "text-sub");
            } else {
                regenerateButton.setText("重新生成纪要");
                regenerateButton.setDisable(true);
                setNotice(readError != null ? readError : (m != null && m.getStatus() == MeetingStatus.ENDED
                        ? "该会议暂无纪要记录（可能录制文件无效或纪要尚未触发生成）。" : ""), "text-sub");
            }
            return;
        }
        regenerateButton.setText("重新生成纪要");

        MinutesStatus st = mn.getStatus();
        String variant = st == MinutesStatus.DONE ? "green" : (st == MinutesStatus.FAILED ? "red" : "blue");
        statusBadge.setText(st == null ? "—" : (st == MinutesStatus.PENDING ? "生成中…" : st.getLabel()));
        statusBadge.getStyleClass().removeAll("badge-green", "badge-gray", "badge-blue", "badge-red", "badge-amber");
        statusBadge.getStyleClass().add("badge-" + variant);

        modelLabel.setText(mn.getModel() == null || mn.getModel().isBlank() ? "—" : mn.getModel());
        keywordsLabel.setText(mn.getKeywords() == null || mn.getKeywords().isBlank() ? "—" : mn.getKeywords());
        wordCountLabel.setText(mn.getWordCount() == null ? "—" : mn.getWordCount() + " 字");
        transcribeLabel.setText(UiCommon.formatMillisAsSeconds(mn.getTranscribeMs()));
        genTimeLabel.setText(UiCommon.formatTime(mn.getUpdateTime() != null ? mn.getUpdateTime() : mn.getCreateTime()));
        openDirButton.setDisable(mn.getFilePath() == null || mn.getFilePath().isBlank());

        boolean generating = st == MinutesStatus.PENDING;
        regenerateButton.setDisable(!isHost || generating);

        if (text != null && !text.isBlank()) {
            contentArea.setText(text);
        } else if (st == MinutesStatus.FAILED) {
            contentArea.setText("（本次纪要生成失败，暂无正文）\n失败原因：" + (mn.getErrorMsg() == null ? "未提供原因" : mn.getErrorMsg())
                    + "\n\n" + (isHost ? "可点击右上角「重新生成纪要」重试。" : "请联系会议主持人重新生成。"));
        } else if (generating) {
            contentArea.setText("正在生成会议纪要…（本地 Whisper 转写中，可关闭本窗口，后台继续）");
        } else {
            contentArea.setText("（暂无正文）");
        }

        StringBuilder notice = new StringBuilder();
        if (fileMissing && mn.getContent() != null && !mn.getContent().isBlank()) {
            notice.append("纪要文件已丢失，仅展示入库文本（路径：").append(mn.getFilePath()).append("）。");
        }
        if (readError != null && !readError.isBlank()) {
            if (notice.length() > 0) {
                notice.append(" ");
            }
            notice.append(readError);
        }
        if (st == MinutesStatus.FAILED && mn.getErrorMsg() != null) {
            if (notice.length() > 0) {
                notice.append(" ");
            }
            notice.append("纪要生成失败：").append(mn.getErrorMsg()).append(isHost ? "，可点击「重新生成纪要」重试。" : "。");
        }
        if (st == MinutesStatus.PENDING) {
            if (notice.length() > 0) {
                notice.append(" ");
            }
            notice.append("纪要生成中…（转写完成后本页会自动刷新）");
        }
        setNotice(notice.toString(), st == MinutesStatus.FAILED ? "text-error" : "text-sub");
    }

    private void setNotice(String message, String styleClass) {
        boolean show = message != null && !message.isBlank();
        noticeLabel.setText(show ? message : "");
        noticeLabel.setVisible(show);
        noticeLabel.setManaged(show);
        noticeLabel.getStyleClass().removeAll("text-error", "text-sub");
        noticeLabel.getStyleClass().add(styleClass);
    }

    // ------------------------------------------------------------ 重新生成

    private void doRegenerate() {
        if (!isHost) {
            FxUtil.errorAlert("仅会议主持人可执行该操作");
            return;
        }
        final long userId = SessionContext.get().userId();
        Minutes mn = this.minutes;

        // H1：无纪要行（异常恢复/上次触发失败）但会议已结束且录制有效 → 直接触发生成（generateAsync）
        if (mn == null) {
            Meeting cur = this.meeting;
            boolean canGenerate = cur != null && cur.getStatus() == MeetingStatus.ENDED
                    && cur.getRecordingStatus() == RecordingStatus.SAVED;
            if (!canGenerate) {
                FxUtil.infoAlert("提示", "该会议暂无纪要记录，无法重新生成");
                return;
            }
            if (!FxUtil.confirmAlert("生成纪要", "将根据录制文件 recordings/meeting_" + meetingNo
                    + ".mp4 调用本地 Whisper 转写生成会议纪要，是否继续？")) {
                return;
            }
            regenerateButton.setDisable(true);
            statusBadge.setText("生成中…");
            statusBadge.getStyleClass().removeAll("badge-green", "badge-gray", "badge-blue", "badge-red", "badge-amber");
            statusBadge.getStyleClass().add("badge-blue");
            setNotice("已提交生成任务，正在调用本地 Whisper 转写…（完成后本页自动刷新）", "text-sub");
            UiCommon.runAsync("生成纪要", () -> {
                AppContext.getInstance().getMinutesService().generateAsync(meetingNo);
                return Boolean.TRUE;
            }, ok -> {
                LOG.info("纪要生成任务已提交（详情页补生成）：meetingNo=" + meetingNo);
                loadAsync();
            }, err -> {
                LOG.log(Level.WARNING, "生成纪要失败：" + UiCommon.errorText(err));
                UiCommon.showError(err);
                loadAsync();
            });
            return;
        }

        MinutesService svc = AppContext.getInstance().getMinutesService();
        boolean generating;
        try {
            generating = svc.isGenerating(meetingNo);
        } catch (RuntimeException e) {
            generating = false;
        }
        if (generating || mn.getStatus() == MinutesStatus.PENDING) {
            FxUtil.infoAlert("提示", "纪要正在生成中，请稍候…（生成中「重新生成纪要」不可用）");
            return;
        }
        if (mn.getId() == null) {
            FxUtil.infoAlert("提示", "该会议暂无纪要记录，无法重新生成");
            return;
        }
        if (mn.getStatus() == MinutesStatus.DONE
                && !FxUtil.confirmAlert("重新生成纪要", "重新生成将覆盖已有纪要文件与入库文本，是否继续？")) {
            return;
        }
        final long minutesId = mn.getId();
        regenerateButton.setDisable(true);
        statusBadge.setText("生成中…");
        statusBadge.getStyleClass().removeAll("badge-green", "badge-gray", "badge-blue", "badge-red", "badge-amber");
        statusBadge.getStyleClass().add("badge-blue");
        setNotice("已提交重新生成任务，正在调用本地 Whisper 转写…", "text-sub");

        UiCommon.runAsync("重新生成纪要", () -> {
            svc.retry(minutesId, userId);
            return Boolean.TRUE;
        }, ok -> {
            // 任务已提交；结果通过 MinutesReadyEvent / MinutesFailedEvent 回来（loadAsync 自动刷新）
            LOG.info("纪要重新生成任务已提交：meetingNo=" + meetingNo);
            loadAsync();
        }, err -> {
            LOG.log(Level.WARNING, "重新生成纪要失败：" + UiCommon.errorText(err));
            UiCommon.showError(err);
            loadAsync();
        });
    }
}
